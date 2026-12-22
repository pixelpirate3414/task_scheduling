package com.taskscheduler.mail.dto.messaging.event;

import com.taskscheduler.mail.dto.report.MailData;

public record SummarizeReportEmailEvent(
        String messageKey,
        MailData payload
) {
}
