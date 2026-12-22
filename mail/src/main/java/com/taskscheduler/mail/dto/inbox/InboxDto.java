package com.taskscheduler.mail.dto.inbox;

import com.taskscheduler.mail.entity.EmailType;

public record InboxDto(
        String messageKey,
        EmailType emailType,
        String payload
) {
}
