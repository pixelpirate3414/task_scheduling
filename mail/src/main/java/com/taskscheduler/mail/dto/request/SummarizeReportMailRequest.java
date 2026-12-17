package com.taskscheduler.mail.dto.request;

public record SummarizeReportMailRequest(
        String messageKey,
        String username,
        String report
) {
}
