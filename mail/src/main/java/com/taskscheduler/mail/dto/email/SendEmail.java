package com.taskscheduler.mail.dto.email;

public record SendEmail(
        String senderEmail,
        String recipientMail,
        String subject,
        String text,
        Boolean isHtml
) {
}
