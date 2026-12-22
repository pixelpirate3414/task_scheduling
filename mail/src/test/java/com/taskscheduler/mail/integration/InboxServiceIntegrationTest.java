package com.taskscheduler.mail.integration;

import com.taskscheduler.mail.PostgresTestcontainersConfiguration;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.entity.InboxMessage;
import com.taskscheduler.mail.mapper.InboxMessageMapperImpl;
import com.taskscheduler.mail.repository.InboxMessageRepository;
import com.taskscheduler.mail.service.outbox.InboxService;
import com.taskscheduler.mail.service.outbox.impl.InboxServiceImpl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import({InboxServiceImpl.class, InboxMessageMapperImpl.class, PostgresTestcontainersConfiguration.class})
class InboxServiceIntegrationTest {

    @Autowired
    private InboxService service;

    @Autowired
    private InboxMessageRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private final JsonMapper jsonMapper = new JsonMapper();

    @BeforeEach
    void cleanInbox() {
        repository.deleteAll();
    }

    @Test
    void receivePersistsIdentityJsonAndReceivedStatus() {
        String payload = """
                {"recipientEmail":"user@example.com","report":{"resume":"Done"}}
                """.strip();
        var identity = identity("key-1");

        var result = service.receive(identity, payload);
        entityManager.flush();
        entityManager.clear();

        var stored = repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, "key-1")
                .orElseThrow();
        assertThat(result.messageKey()).isEqualTo("key-1");
        assertThat(result.emailType()).isEqualTo(EmailType.SUMMARIZATION_REPORT);
        assertThat(jsonMapper.readTree(stored.getPayload())).isEqualTo(jsonMapper.readTree(payload));
        assertThat(stored.getStatus()).isEqualTo(InboxMessage.Status.RECEIVED);
    }

    @Test
    void receiveKeepsFirstRecordWhenIdentityIsRepeated() {
        var identity = identity("duplicate-key");
        String firstPayload = "{\"report\":\"first\"}";
        String secondPayload = "{\"report\":\"second\"}";

        service.receive(identity, firstPayload);
        var originalId = repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, "duplicate-key")
                .orElseThrow()
                .getId();
        var duplicate = service.receive(identity, secondPayload);
        entityManager.flush();
        entityManager.clear();

        var stored = repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, "duplicate-key")
                .orElseThrow();
        assertThat(stored.getId()).isEqualTo(originalId);
        assertThat(jsonMapper.readTree(duplicate.payload())).isEqualTo(jsonMapper.readTree(firstPayload));
        assertThat(jsonMapper.readTree(stored.getPayload())).isEqualTo(jsonMapper.readTree(firstPayload));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void findReturnsExistingMessageAndEmptyForMissingIdentity() {
        var identity = identity("key-1");
        service.receive(identity, "{}");

        assertThat(service.find(identity)).isPresent();
        assertThat(service.find(identity("missing"))).isEmpty();
    }

    @Test
    void completeAndRetryPersistStateAndLockChanges() {
        var completedIdentity = identity("complete-key");
        service.receive(completedIdentity, "{}");
        service.claimBatchForProcess(1);

        service.complete(completedIdentity);
        entityManager.flush();
        entityManager.clear();

        var completed = repository.findByEmailTypeAndMessageKey(
                EmailType.SUMMARIZATION_REPORT, "complete-key").orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(InboxMessage.Status.PROCESSED);
        assertThat(completed.getProcessedAt()).isNotNull();
        assertThat(completed.getLockedUntil()).isNull();

        var retriedIdentity = identity("retry-key");
        service.receive(retriedIdentity, "{}");
        service.claimBatchForProcess(1);
        service.retry(retriedIdentity);
        entityManager.flush();
        entityManager.clear();

        var retried = repository.findByEmailTypeAndMessageKey(
                EmailType.SUMMARIZATION_REPORT, "retry-key").orElseThrow();
        assertThat(retried.getStatus()).isEqualTo(InboxMessage.Status.RECEIVED);
        assertThat(retried.getLockedUntil()).isNull();
    }

    @Test
    void claimBatchIncludesReceivedAndExpiredLocksButExcludesActiveAndProcessed() {
        service.receive(identity("received"), "{}");
        var expired = receiveAndMoveToWork("expired");
        receiveAndMoveToWork("active");
        var processed = receiveAndMoveToWork("processed");
        processed.complete();
        repository.saveAndFlush(processed);
        jdbcTemplate.update("UPDATE inbox_messages SET locked_until = NOW() - INTERVAL '1 second' WHERE message_key = 'expired'");
        entityManager.clear();

        var batch = service.claimBatchForProcess(10);

        assertThat(batch).extracting(message -> message.messageKey())
                .containsExactlyInAnyOrder("received", "expired");
        assertThat(batch).allSatisfy(message -> assertThat(message.emailType())
                .isEqualTo(EmailType.SUMMARIZATION_REPORT));
    }

    @Test
    void claimBatchHonorsLimit() {
        service.receive(identity("key-1"), "{}");
        service.receive(identity("key-2"), "{}");

        assertThat(service.claimBatchForProcess(1)).hasSize(1);
    }

    private InboxMessage receiveAndMoveToWork(String messageKey) {
        var identity = identity(messageKey);
        service.receive(identity, "{}");
        var message = repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, messageKey)
                .orElseThrow();
        message.inWork();
        repository.saveAndFlush(message);
        return message;
    }

    private InboxIdentity identity(String messageKey) {
        return new InboxIdentity(messageKey, EmailType.SUMMARIZATION_REPORT);
    }
}
