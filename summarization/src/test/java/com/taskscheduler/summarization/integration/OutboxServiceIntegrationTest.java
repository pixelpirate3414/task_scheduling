package com.taskscheduler.summarization.integration;

import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.repository.OutboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.OutboxService;
import com.taskscheduler.summarization.service.outbox.impl.OutboxServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.shaded.com.fasterxml.jackson.core.JsonProcessingException;
import org.testcontainers.shaded.com.fasterxml.jackson.databind.json.JsonMapper;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import({OutboxServiceImpl.class, PostgresTestcontainersConfiguration.class})
class OutboxServiceIntegrationTest {

    @Autowired private OutboxService service;
    @Autowired private OutboxMessageRepository repository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;

    private final JsonMapper jsonMapper = new JsonMapper();

    @BeforeEach
    void cleanOutbox() {
        repository.deleteAll();
    }

    @Test
    void savePersistsJsonAndKeepsOriginalRecordOnDuplicate() throws JsonProcessingException {
        var first = service.save("corr-1", "reply.v1", "key-1", "{\"report\":\"one\"}");
        var duplicate = service.save("corr-2", "reply.v1", "key-1", "{\"report\":\"two\"}");

        assertThat(duplicate.getId()).isEqualTo(first.getId());
        assertThat(duplicate.getCorrelationId()).isEqualTo("corr-1");
        assertThat(jsonMapper.readTree(duplicate.getPayload()))
                .isEqualTo(jsonMapper.readTree(first.getPayload()));
        assertThat(repository.findByDestinationAndMessageKey("reply.v1", "key-1")).isPresent();
    }

    @Test
    void publishAndRetryPersistStateAndLockChanges() {
        var pending = service.save("corr-1", "reply.v1", "key-1", "{}");
        pending.inWork();
        repository.saveAndFlush(pending);

        var published = service.markPublished("reply.v1", "key-1");
        entityManager.flush();
        entityManager.refresh(published);
        assertThat(published.getStatus()).isEqualTo(OutboxMessage.Status.PUBLISHED);
        assertThat(published.getPublishedAt()).isNotNull();
        assertThat(published.getLockedUntil()).isNull();

        var another = service.save("corr-2", "reply.v1", "key-2", "{}");
        another.inWork();
        repository.saveAndFlush(another);
        var retried = service.retry("reply.v1", "key-2");
        entityManager.flush();
        entityManager.refresh(retried);
        assertThat(retried.getStatus()).isEqualTo(OutboxMessage.Status.PENDING);
        assertThat(retried.getLockedUntil()).isNull();
    }

    @Test
    void claimBatchIncludesPendingAndExpiredLocksButExcludesActiveAndPublished() {
        service.save("corr-1", "reply.v1", "pending", "{}");
        var expired = service.save("corr-2", "reply.v1", "expired", "{}");
        expired.inWork();
        repository.saveAndFlush(expired);
        var active = service.save("corr-3", "reply.v1", "active", "{}");
        active.inWork();
        repository.saveAndFlush(active);
        var published = service.save("corr-4", "reply.v1", "published", "{}");
        published.publish();
        repository.saveAndFlush(published);
        jdbcTemplate.update("UPDATE outbox_messages SET locked_until = NOW() - INTERVAL '1 second' WHERE message_key = 'expired'");
        entityManager.clear();

        var batch = service.claimBatchForProcess(2);

        assertThat(batch).extracting(OutboxMessage::getMessageKey).containsExactlyInAnyOrder("pending", "expired");
        assertThat(batch).allSatisfy(message -> {
            assertThat(message.getStatus()).isEqualTo(OutboxMessage.Status.IN_WORK);
            assertThat(message.getLockedUntil()).isNotNull();
        });
    }

    @Test
    void claimBatchHonorsLimit() {
        service.save("corr-1", "reply.v1", "key-1", "{}");
        service.save("corr-2", "reply.v1", "key-2", "{}");

        assertThat(service.claimBatchForProcess(1)).hasSize(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentClaimSkipsRowLockedByAnotherTransaction() throws Exception {
        service.save("corr-1", "reply.v1", "key-1", "{}");
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var firstClaim = executor.submit(() -> transaction.execute(status -> {
                try {
                    var result = repository.claimBatchForProcess(1);
                    locked.countDown();
                    if (!release.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to release outbox row lock");
                    }
                    return result;
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            }));

            try {
                assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
                var secondClaim = transaction.execute(status -> repository.claimBatchForProcess(1));
                assertThat(secondClaim).isEmpty();
            } finally {
                release.countDown();
            }
            assertThat(firstClaim.get(10, TimeUnit.SECONDS)).hasSize(1);
        }
    }
}
