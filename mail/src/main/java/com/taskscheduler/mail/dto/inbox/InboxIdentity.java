package com.taskscheduler.mail.dto.inbox;

import com.taskscheduler.mail.entity.EmailType;

public record InboxIdentity(
        String messageKey,
        EmailType emailType
) {
}
