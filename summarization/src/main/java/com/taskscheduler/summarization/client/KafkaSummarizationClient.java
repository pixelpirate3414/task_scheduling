package com.taskscheduler.summarization.client;

import com.taskscheduler.summarization.dto.response.SummarizeResponse;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

@Component
@RequiredArgsConstructor
public class KafkaSummarizationClient {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public CompletableFuture<?> publish(
            String destination,
            String correlationId,
            String messageKey,
            SummarizeResponse response
    ) {
        var record = new ProducerRecord<String, Object>(
                destination,
                messageKey,
                response
        );
        record.headers().add(
                KafkaHeaders.CORRELATION_ID,
                correlationId.getBytes(StandardCharsets.UTF_8)
        );
        return kafkaTemplate.send(record);
    }
}
