package com.taskscheduler.summarization.configuration;

import lombok.Getter;

@Getter
public enum RpcKafkaTopics {

    RPC_SUMMARIZATION_REQUEST("summarization.request.v1"),
    RPC_SUMMARIZATION_RESPONSE("summarization.response.v1");

    final String topic;

    RpcKafkaTopics(String topic) {
        this.topic = topic;
    }
}
