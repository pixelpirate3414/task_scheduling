package com.taskscheduler.mail.dto.email;

import com.taskscheduler.mail.entity.EmailType;

public record CreateEmail(
        String idempotencyKey,
        String senderEmail,
        String recipientEmail,
        EmailType emailType,
        String subject,
        String payload
) {
}
