package com.taskscheduler.mail.config;

import lombok.Getter;

@Getter
public enum EventKafkaTopics {

    EMAIL_SUMMARIZATION_REPORT_REQUEST("email.send_report.v1");

    final String topic;

    EventKafkaTopics(String topic) {
        this.topic = topic;
    }
}
