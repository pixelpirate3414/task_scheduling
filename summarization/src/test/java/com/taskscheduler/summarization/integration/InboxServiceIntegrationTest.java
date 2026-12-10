package com.taskscheduler.summarization.integration;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.repository.InboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.InboxService;
import com.taskscheduler.summarization.service.outbox.impl.InboxServiceImpl;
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
@Import({InboxServiceImpl.class, PostgresTestcontainersConfiguration.class})
class InboxServiceIntegrationTest {

    @Autowired private InboxService service;
    @Autowired private InboxMessageRepository repository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;

    private final JsonMapper jsonMapper = new JsonMapper();

    @BeforeEach
    void cleanInbox() {
        repository.deleteAll();
    }

    @Test
    void receivePersistsJsonAndKeepsOriginalRecordOnDuplicate() throws JsonProcessingException {
        var first = service.receive("corr-1", "reply.v1", EventType.LLM_SUMMARIZE, "key-1", "{\"report\":\"one\"}");
        var duplicate = service.receive("corr-2", "reply.v2", EventType.LLM_SUMMARIZE, "key-1", "{\"report\":\"two\"}");

        assertThat(duplicate.getId()).isEqualTo(first.getId());
        assertThat(duplicate.getCorrelationId()).isEqualTo("corr-1");
        assertThat(duplicate.getReplyTopic()).isEqualTo("reply.v1");
        assertThat(jsonMapper.readTree(duplicate.getPayload()))
                .isEqualTo(jsonMapper.readTree(first.getPayload()));
        assertThat(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "key-1")).isPresent();
    }

    @Test
    void findReturnsEmptyWhenMessageDoesNotExist() {
        assertThat(service.find(EventType.LLM_SUMMARIZE, "absent")).isEmpty();
    }

    @Test
    void completeAndRetryPersistStateAndLockChanges() {
        var message = service.receive("corr-1", "reply.v1", EventType.LLM_SUMMARIZE, "key-1", "{}");
        message.inWork();
        repository.saveAndFlush(message);

        var completed = service.complete(EventType.LLM_SUMMARIZE, "key-1");
        entityManager.flush();
        entityManager.refresh(completed);
        assertThat(completed.getStatus()).isEqualTo(InboxMessage.Status.PROCESSED);
        assertThat(completed.getProcessedAt()).isNotNull();
        assertThat(completed.getLockedUntil()).isNull();

        var another = service.receive("corr-2", "reply.v1", EventType.LLM_SUMMARIZE, "key-2", "{}");
        another.inWork();
        repository.saveAndFlush(another);
        var retried = service.retry(EventType.LLM_SUMMARIZE, "key-2");
        entityManager.flush();
        entityManager.refresh(retried);
        assertThat(retried.getStatus()).isEqualTo(InboxMessage.Status.RECEIVED);
        assertThat(retried.getLockedUntil()).isNull();
    }

    @Test
    void claimBatchIncludesReceivedAndExpiredLocksButExcludesActiveAndProcessed() {
        service.receive("corr-1", "reply.v1", EventType.LLM_SUMMARIZE, "received", "{}");
        var expired = service.receive("corr-2", "reply.v1", EventType.LLM_SUMMARIZE, "expired", "{}");
        expired.inWork();
        repository.saveAndFlush(expired);
        var active = service.receive("corr-3", "reply.v1", EventType.LLM_SUMMARIZE, "active", "{}");
        active.inWork();
        repository.saveAndFlush(active);
        var processed = service.receive("corr-4", "reply.v1", EventType.LLM_SUMMARIZE, "processed", "{}");
        processed.inWork();
        processed.complete();
        repository.saveAndFlush(processed);
        jdbcTemplate.update("UPDATE inbox_messages SET locked_until = NOW() - INTERVAL '1 second' WHERE message_key = 'expired'");
        entityManager.clear();

        var batch = service.claimBatchForProcess(2);

        assertThat(batch).extracting(InboxMessage::getMessageKey).containsExactlyInAnyOrder("received", "expired");
        assertThat(batch).allSatisfy(message -> {
            assertThat(message.getStatus()).isEqualTo(InboxMessage.Status.IN_WORK);
            assertThat(message.getLockedUntil()).isNotNull();
        });
    }

    @Test
    void claimBatchHonorsLimit() {
        service.receive("corr-1", "reply.v1", EventType.LLM_SUMMARIZE, "key-1", "{}");
        service.receive("corr-2", "reply.v1", EventType.LLM_SUMMARIZE, "key-2", "{}");

        assertThat(service.claimBatchForProcess(1)).hasSize(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentClaimSkipsRowLockedByAnotherTransaction() throws Exception {
        service.receive("corr-1", "reply.v1", EventType.LLM_SUMMARIZE, "key-1", "{}");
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
                        throw new IllegalStateException("Timed out waiting to release inbox row lock");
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
