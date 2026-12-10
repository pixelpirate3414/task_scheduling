package com.taskscheduler.summarization.integration;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.repository.InboxMessageRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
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
@Import(PostgresTestcontainersConfiguration.class)
class InboxMessageRepositoryTest {

    @Autowired private InboxMessageRepository repository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    private final JsonMapper jsonMapper = new JsonMapper();

    @BeforeEach
    void cleanInbox() {
        repository.deleteAll();
    }

    @Test
    void saveIfAbsentKeepsOriginalRecordForDuplicateEventTypeAndMessageKey() throws JsonProcessingException {
        int firstInsert = repository.saveIfAbsent(
                "corr-1", "reply.v1", EventType.LLM_SUMMARIZE.name(), "key-1", "{\"report\":\"one\"}");
        int duplicateInsert = repository.saveIfAbsent(
                "corr-2", "reply.v2", EventType.LLM_SUMMARIZE.name(), "key-1", "{\"report\":\"two\"}");
        entityManager.clear();

        var stored = repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "key-1");

        assertThat(firstInsert).isEqualTo(1);
        assertThat(duplicateInsert).isZero();
        assertThat(stored).isPresent();
        assertThat(stored.orElseThrow().getCorrelationId()).isEqualTo("corr-1");
        assertThat(stored.orElseThrow().getReplyTopic()).isEqualTo("reply.v1");
        assertThat(jsonMapper.readTree(stored.orElseThrow().getPayload()))
                .isEqualTo(jsonMapper.readTree(stored.orElseThrow().getPayload()));
        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void findsByEventTypeAndMessageKeyOrReturnsEmpty() {
        repository.saveIfAbsent("corr-1", "reply.v1", EventType.LLM_SUMMARIZE.name(), "key-1", "{}");
        entityManager.clear();

        assertThat(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "key-1")).isPresent();
        assertThat(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "missing")).isEmpty();
    }

    @Test
    void findForUpdateReturnsMatchingRowOrEmpty() {
        repository.saveIfAbsent("corr-1", "reply.v1", EventType.LLM_SUMMARIZE.name(), "key-1", "{}");
        entityManager.flush();
        entityManager.clear();

        var found = repository.findForUpdate(EventType.LLM_SUMMARIZE.name(), "key-1");
        var missing = repository.findForUpdate(EventType.LLM_SUMMARIZE.name(), "missing");

        assertThat(found).isPresent();
        assertThat(found.orElseThrow().getMessageKey()).isEqualTo("key-1");
        assertThat(missing).isEmpty();
    }

    @Test
    void claimBatchSelectsOnlyReceivedAndExpiredLocksInReceivedOrder() {
        insertMessage("early-received");
        insertMessage("expired-lock");
        insertMessage("active-lock");
        insertMessage("processed");
        insertMessage("late-received");
        jdbcTemplate.update("""
                UPDATE inbox_messages
                SET received_at = CASE message_key
                    WHEN 'early-received' THEN NOW() - INTERVAL '5 minutes'
                    WHEN 'expired-lock' THEN NOW() - INTERVAL '4 minutes'
                    WHEN 'active-lock' THEN NOW() - INTERVAL '3 minutes'
                    WHEN 'processed' THEN NOW() - INTERVAL '2 minutes'
                    WHEN 'late-received' THEN NOW() - INTERVAL '1 minute'
                END,
                status = CASE message_key
                    WHEN 'expired-lock' THEN 'IN_WORK'
                    WHEN 'active-lock' THEN 'IN_WORK'
                    WHEN 'processed' THEN 'PROCESSED'
                    ELSE 'RECEIVED'
                END,
                locked_until = CASE message_key
                    WHEN 'expired-lock' THEN NOW() - INTERVAL '1 second'
                    WHEN 'active-lock' THEN NOW() + INTERVAL '1 minute'
                    ELSE NULL
                END
                """);
        entityManager.clear();

        var batch = repository.claimBatchForProcess(10);

        assertThat(batch).extracting(InboxMessage::getMessageKey)
                .containsExactly("early-received", "expired-lock", "late-received");
        assertThat(batch).extracting(InboxMessage::getStatus)
                .containsExactly(InboxMessage.Status.RECEIVED, InboxMessage.Status.IN_WORK,
                        InboxMessage.Status.RECEIVED);
        assertThat(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "active-lock")).isPresent();
        assertThat(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "processed")).isPresent();
    }

    @Test
    void claimBatchHonorsBatchSize() {
        insertMessage("first");
        insertMessage("second");
        insertMessage("third");
        jdbcTemplate.update("""
                UPDATE inbox_messages
                SET received_at = CASE message_key
                    WHEN 'first' THEN NOW() - INTERVAL '3 minutes'
                    WHEN 'second' THEN NOW() - INTERVAL '2 minutes'
                    WHEN 'third' THEN NOW() - INTERVAL '1 minute'
                END
                """);
        entityManager.clear();

        var batch = repository.claimBatchForProcess(2);

        assertThat(batch).extracting(InboxMessage::getMessageKey).containsExactly("first", "second");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void claimBatchSkipsRowLockedByAnotherTransaction() throws Exception {
        var seedTransaction = new TransactionTemplate(transactionManager);
        seedTransaction.executeWithoutResult(status -> insertMessage("key-1"));

        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var firstClaim = executor.submit(() -> transaction.execute(status -> {
                var result = repository.claimBatchForProcess(1);
                locked.countDown();
                try {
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

    private void insertMessage(String messageKey) {
        repository.saveIfAbsent("corr-1", "reply.v1", EventType.LLM_SUMMARIZE.name(), messageKey, "{}");
    }
}
