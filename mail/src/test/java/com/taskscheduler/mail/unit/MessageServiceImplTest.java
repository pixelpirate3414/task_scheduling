package com.taskscheduler.mail.unit;

import com.taskscheduler.mail.dto.email.CreateEmail;
import com.taskscheduler.mail.dto.email.EmailDto;
import com.taskscheduler.mail.dto.email.SendEmail;
import com.taskscheduler.mail.dto.inbox.InboxDto;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.dto.report.MailData;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.service.email.EmailService;
import com.taskscheduler.mail.service.email.impl.MessageServiceImpl;
import com.taskscheduler.mail.service.outbox.InboxService;
import com.taskscheduler.mail.util.EmailUtils;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.concurrent.ExecutorService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    private static final String PAYLOAD = """
            {"recipientEmail":"ada@example.com","periodStart":"2026-12-01","periodEnd":"2026-12-22"}
            """;
    private static final String REPORT_HTML = "<html>Report</html>";

    @Mock private InboxService inboxService;
    @Mock private EmailService emailService;
    @Mock private ExecutorService executor;
    @Mock private EmailUtils emailUtils;
    @Mock private JsonMapper jsonMapper;
    @Mock private TransactionTemplate transactionTemplate;

    private MessageServiceImpl messageService;

    @BeforeEach
    void setUp() {
        messageService = new MessageServiceImpl(
                inboxService, emailService, executor, emailUtils, jsonMapper, transactionTemplate);
        lenient().doAnswer(invocation -> {
            Runnable task = invocation.getArgument(0);
            task.run();
            return null;
        }).when(executor).execute(any(Runnable.class));
        lenient().when(emailService.createNewOrReturnExisting(any(CreateEmail.class)))
                .thenReturn(emailDto());
    }

    @Test
    void processInboxDoesNothingWhenClaimedBatchIsEmpty() {
        when(inboxService.claimBatchForProcess(5)).thenReturn(List.of());

        messageService.processInbox(5);

        verify(inboxService).claimBatchForProcess(5);
        verifyNoInteractions(emailService, executor, emailUtils, jsonMapper);
    }

    @Test
    void processInboxPreparesAndSendsEmailBeforeCompletingMessage() throws MessagingException {
        InboxDto inboxMessage = inboxMessage("message-1");
        InboxIdentity identity = new InboxIdentity("message-1", EmailType.SUMMARIZATION_REPORT);
        MailData mailData = mailData();
        when(inboxService.claimBatchForProcess(3)).thenReturn(List.of(inboxMessage));
        when(jsonMapper.readValue(PAYLOAD, MailData.class)).thenReturn(mailData);
        when(emailUtils.generateIdempotencyKey("ada@example.com", "2026-12-01", "2026-12-22"))
                .thenReturn("ada@example.com:2026-12-01-2026-12-22");
        when(emailUtils.generateHtml(mailData)).thenReturn(REPORT_HTML);

        messageService.processInbox(3);

        InOrder order = inOrder(emailService, inboxService);
        order.verify(emailService).createNewOrReturnExisting(new CreateEmail(
                "ada@example.com:2026-12-01-2026-12-22",
                "report.noreply@task_scheduler.com",
                "ada@example.com",
                EmailType.SUMMARIZATION_REPORT,
                "report",
                PAYLOAD
        ));
        verify(emailUtils).generateHtml(mailData);
        order.verify(emailService).send(new SendEmail(
                "report.noreply@task_scheduler.com",
                "ada@example.com",
                "report",
                REPORT_HTML,
                true
        ));
        order.verify(inboxService).complete(identity);
        verify(inboxService, never()).retry(identity);
    }

    @Test
    void processInboxRetriesWhenPayloadCannotBeRead() {
        InboxIdentity identity = new InboxIdentity("bad-payload", EmailType.SUMMARIZATION_REPORT);
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(inboxMessage("bad-payload")));
        when(jsonMapper.readValue(PAYLOAD, MailData.class))
                .thenThrow(new IllegalArgumentException("Malformed payload"));

        messageService.processInbox(1);

        verify(inboxService).retry(identity);
        verify(inboxService, never()).complete(identity);
        verifyNoInteractions(emailService, emailUtils);
    }

    @Test
    void processInboxRetriesWhenEmailPreparationFails() throws MessagingException {
        InboxIdentity identity = new InboxIdentity("prepare-failure", EmailType.SUMMARIZATION_REPORT);
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(inboxMessage("prepare-failure")));
        when(jsonMapper.readValue(PAYLOAD, MailData.class)).thenReturn(mailData());
        when(emailService.createNewOrReturnExisting(any(CreateEmail.class)))
                .thenThrow(new IllegalStateException("Email persistence failed"));

        messageService.processInbox(1);

        verify(inboxService).retry(identity);
        verify(inboxService, never()).complete(identity);
        verify(emailService, never()).send(any(SendEmail.class));
        verify(emailUtils, never()).generateHtml(any(MailData.class));
    }

    @Test
    void processInboxRetriesWhenHtmlGenerationFails() throws MessagingException {
        InboxIdentity identity = new InboxIdentity("html-failure", EmailType.SUMMARIZATION_REPORT);
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(inboxMessage("html-failure")));
        when(jsonMapper.readValue(PAYLOAD, MailData.class)).thenReturn(mailData());
        when(emailUtils.generateHtml(any(MailData.class)))
                .thenThrow(new IllegalStateException("Template failed"));

        messageService.processInbox(1);

        verify(inboxService).retry(identity);
        verify(inboxService, never()).complete(identity);
        verify(emailService, never()).send(any(SendEmail.class));
    }

    @Test
    void processInboxRetriesWhenSendingEmailFails() throws MessagingException {
        InboxIdentity identity = new InboxIdentity("send-failure", EmailType.SUMMARIZATION_REPORT);
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(inboxMessage("send-failure")));
        when(jsonMapper.readValue(PAYLOAD, MailData.class)).thenReturn(mailData());
        when(emailUtils.generateHtml(any(MailData.class))).thenReturn(REPORT_HTML);
        doThrow(new MessagingException("SMTP unavailable"))
                .when(emailService).send(any(SendEmail.class));

        messageService.processInbox(1);

        verify(inboxService).retry(identity);
        verify(inboxService, never()).complete(identity);
    }

    @Test
    void processInboxContinuesAfterOneMessageFails() throws MessagingException {
        InboxDto failedMessage = inboxMessage("failed-message");
        InboxDto successfulMessage = inboxMessage("successful-message");
        InboxIdentity failedIdentity = new InboxIdentity("failed-message", EmailType.SUMMARIZATION_REPORT);
        InboxIdentity successfulIdentity = new InboxIdentity("successful-message", EmailType.SUMMARIZATION_REPORT);
        MailData mailData = mailData();
        when(inboxService.claimBatchForProcess(2)).thenReturn(List.of(failedMessage, successfulMessage));
        when(jsonMapper.readValue(PAYLOAD, MailData.class))
                .thenThrow(new IllegalArgumentException("Malformed payload"))
                .thenReturn(mailData);
        when(emailUtils.generateIdempotencyKey("ada@example.com", "2026-12-01", "2026-12-22"))
                .thenReturn("ada@example.com:2026-12-01-2026-12-22");
        when(emailUtils.generateHtml(mailData)).thenReturn(REPORT_HTML);

        messageService.processInbox(2);

        verify(inboxService).retry(failedIdentity);
        verify(inboxService).complete(successfulIdentity);
        verify(emailService).send(any(SendEmail.class));
    }

    private InboxDto inboxMessage(String messageKey) {
        return new InboxDto(messageKey, EmailType.SUMMARIZATION_REPORT, PAYLOAD);
    }

    private MailData mailData() {
        return new MailData(
                "ada@example.com",
                "2026-12-01",
                "2026-12-22",
                2,
                1,
                1,
                50,
                new MailData.Report("Completed one task", "Finished a task", List.of(), List.of(), List.of(), List.of())
        );
    }

    private EmailDto emailDto() {
        return new EmailDto(
                "report.noreply@task_scheduler.com",
                "ada@example.com",
                EmailType.SUMMARIZATION_REPORT,
                "report",
                PAYLOAD
        );
    }
}
