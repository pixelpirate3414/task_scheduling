package com.taskscheduler.mail.integration;

import com.taskscheduler.mail.PostgresTestcontainersConfiguration;
import com.taskscheduler.mail.config.ExecutorConfig;
import com.taskscheduler.mail.dto.email.EmailDto;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.dto.report.MailData;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.entity.InboxMessage;
import com.taskscheduler.mail.mapper.InboxMessageMapperImpl;
import com.taskscheduler.mail.repository.InboxMessageRepository;
import com.taskscheduler.mail.service.email.EmailService;
import com.taskscheduler.mail.service.email.MessageService;
import com.taskscheduler.mail.service.email.impl.MessageServiceImpl;
import com.taskscheduler.mail.service.outbox.InboxService;
import com.taskscheduler.mail.service.outbox.impl.InboxServiceImpl;
import com.taskscheduler.mail.util.EmailUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DataJpaTest
@Import({
        PostgresTestcontainersConfiguration.class,
        InboxServiceImpl.class,
        InboxMessageMapperImpl.class,
        MessageServiceImpl.class,
        ExecutorConfig.class
})
class MessageServiceIntegrationTest {

    private static final String PAYLOAD = """
            {
              "recipientEmail":"ada@example.com",
              "periodStart":"2026-12-01",
              "periodEnd":"2026-12-22",
              "totalTasks":2,
              "finishedTasks":1,
              "unfinishedTasks":1,
              "completionPercentage":50,
              "report":{
                "resume":"Completed one task",
                "mainAchievement":"Finished a task",
                "finished":[],
                "unfinished":[],
                "overdue":[],
                "recommendations":[]
              }
            }
            """;
    @Autowired private MessageService messageService;
    @Autowired private InboxService inboxService;
    @Autowired private InboxMessageRepository inboxRepository;

    private final JsonMapper assertionJsonMapper = new JsonMapper();

    @MockitoBean private EmailService emailService;
    @MockitoBean private EmailUtils emailUtils;
    @MockitoBean private JsonMapper jsonMapper;
    @MockitoBean private TransactionTemplate transactionTemplate;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void processInboxMarksPersistedMessageProcessedAfterEmailIsSent() {
        String messageKey = "message-service-integration-" + UUID.randomUUID();
        InboxIdentity identity = new InboxIdentity(messageKey, EmailType.SUMMARIZATION_REPORT);
        MailData mailData = new MailData(
                "ada@example.com",
                "2026-12-01",
                "2026-12-22",
                2,
                1,
                1,
                50,
                new MailData.Report("Completed one task", "Finished a task", List.of(), List.of(), List.of(), List.of())
        );
        String reportHtml = "<html>Completed one task</html>";
        when(jsonMapper.readValue(anyString(), eq(MailData.class))).thenReturn(mailData);
        when(emailUtils.generateHtml(any())).thenReturn(reportHtml);
        when(emailService.createNewOrReturnExisting(any()))
                .thenReturn(new EmailDto(
                        "report.noreply@task_scheduler.com",
                        "ada@example.com",
                        EmailType.SUMMARIZATION_REPORT,
                        "report",
                        PAYLOAD
                ));

        inboxService.receive(identity, PAYLOAD);
        messageService.processInbox(10);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            InboxMessage stored = inboxRepository
                    .findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, messageKey)
                    .orElseThrow();
            assertThat(stored.getStatus()).isEqualTo(InboxMessage.Status.PROCESSED);
            assertThat(stored.getProcessedAt()).isNotNull();
            assertThat(stored.getLockedUntil()).isNull();
            assertThat(assertionJsonMapper.readTree(stored.getPayload()))
                    .isEqualTo(assertionJsonMapper.readTree(PAYLOAD));
            verify(emailService).send(any());
        });
    }
}
