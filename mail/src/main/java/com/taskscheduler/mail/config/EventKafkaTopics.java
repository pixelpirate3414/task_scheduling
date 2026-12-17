package com.taskscheduler.mail.config;

import lombok.Getter;

@Getter
public enum EventKafkaTopics {

    MAIL_SUMMARIZATION_REPORT_REQUEST("email.send_report.v1");

    final String topic;

    EventKafkaTopics(String topic) {
        this.topic = topic;
    }
}
