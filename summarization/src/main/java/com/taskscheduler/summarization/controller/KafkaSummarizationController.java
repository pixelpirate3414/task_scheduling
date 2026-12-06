package com.taskscheduler.summarization.controller;

import com.taskscheduler.summarization.dto.request.SummarizeRequest;
import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.service.outbox.InboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class KafkaSummarizationController {

    private final InboxService inboxService;
    private final JsonMapper jsonMapper;

    @KafkaListener(
            topics = "#{T(com.taskscheduler.summarization.configuration.RpcKafkaTopics).RPC_SUMMARIZATION_REQUEST.topic}",
            groupId = "summarization-service")
    public void request(
            @Header(KafkaHeaders.CORRELATION_ID) byte[] correlationId,
            @Header(KafkaHeaders.REPLY_TOPIC) byte[] replyTopic,
            @Payload SummarizeRequest request,
            Acknowledgment acknowledgment) {

        inboxService.receive(
                new String(correlationId, StandardCharsets.UTF_8),
                new String(replyTopic, StandardCharsets.UTF_8),
                EventType.LLM_SUMMARIZE,
                request.messageKey(),
                jsonMapper.writeValueAsString(request));

        acknowledgment.acknowledge();
    }
}
