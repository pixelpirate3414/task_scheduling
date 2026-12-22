package com.taskscheduler.mail.dto.report;

import java.util.List;

public record MailData(
        String recipientEmail,
        String periodStart,
        String periodEnd,
        int totalTasks,
        int finishedTasks,
        int unfinishedTasks,
        int completionPercentage,
        Report report
) {
    public record Report(
            String resume,
            String mainAchievement,
            List<Task> finished,
            List<Task> unfinished,
            List<Task> overdue,
            List<String> recommendations
    ) {}

    public record Task(
            String title,
            String body
    ) {
    }
}
