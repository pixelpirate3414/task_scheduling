package com.taskscheduler.mail.service.email.impl;

import com.taskscheduler.mail.dto.email.CreateEmail;
import com.taskscheduler.mail.dto.email.EmailDto;
import com.taskscheduler.mail.dto.email.SendEmail;
import com.taskscheduler.mail.dto.inbox.InboxDto;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.dto.report.MailData;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.service.email.EmailService;
import com.taskscheduler.mail.service.outbox.InboxService;
import com.taskscheduler.mail.service.email.MessageService;
import com.taskscheduler.mail.util.EmailUtils;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageServiceImpl implements MessageService {

    private static final String DEFAULT_SENDER = "report.noreply@task_scheduler.com";
    private static final String REPORT_TEMPLATE = "report";

    private final InboxService inboxService;
    private final EmailService emailService;
    private final ExecutorService executor;
    private final EmailUtils emailUtils;
    private final JsonMapper jsonMapper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void processInbox(int batchSize) {
        var messages = inboxService.claimBatchForProcess(batchSize);
        if (messages.isEmpty()) {
            log.info("No Inbox messages found");
            return;
        }
        messages.forEach(this::processInboxMessage);
    }

    private void processInboxMessage(InboxDto message) {
        var identity = new InboxIdentity(message.messageKey(), message.emailType());

        CompletableFuture.runAsync(() -> sendReport(message), executor)
                .thenRun(() -> inboxService.complete(identity))
                .handle((_, ex) -> {
                    if (ex != null) {
                        log.error("Failed to process inbox message, messageKey={}", message.messageKey(), ex);
                        inboxService.retry(identity);
                    }
                    return null;
                });
    }

    private void sendReport(InboxDto message) {
        var data = jsonMapper.readValue(message.payload(), MailData.class);
        var email = prepareEmail(data, message.emailType(), message.payload());
        var reportHtml = emailUtils.generateHtml(data);

        try {
            emailService.send(new SendEmail(
                    email.senderEmail(),
                    email.recipientEmail(),
                    email.subject(),
                    reportHtml,
                    true
            ));
        } catch (MessagingException e) {
            throw new IllegalStateException("Failed to send email for messageKey=" + message.messageKey(), e);
        }
    }

    private EmailDto prepareEmail(MailData data, EmailType emailType, String payload) {
        var idempotencyKey = emailUtils.generateIdempotencyKey(
                data.recipientEmail(),
                data.periodStart(),
                data.periodEnd()
        );

        return emailService.createNewOrReturnExisting(new CreateEmail(
                idempotencyKey,
                DEFAULT_SENDER,
                data.recipientEmail(),
                emailType,
                REPORT_TEMPLATE,
                payload
        ));
    }
}
