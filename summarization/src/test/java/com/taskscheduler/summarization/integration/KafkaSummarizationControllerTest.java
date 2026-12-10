package com.taskscheduler.summarization.integration;

import com.taskscheduler.summarization.SummarizationApplication;
import com.taskscheduler.summarization.configuration.RpcKafkaTopics;
import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.repository.InboxMessageRepository;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.apache.kafka.clients.consumer.ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG;

@SpringBootTest(
        classes = SummarizationApplication.class,
        properties = {"spring.ai.google.genai.api-key=test-key"}
)
@Import(TestcontainersConfiguration.class)
class KafkaSummarizationControllerTest {

    private static final String GROUP_ID = "summarization-service";
    private static final String CORRELATION_ID = "correlation-\u00E4-42";
    private static final String REPLY_TOPIC = "task.reply.v1";

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private InboxMessageRepository inboxMessageRepository;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private KafkaConnectionDetails kafkaConnectionDetails;

    @BeforeEach
    void cleanInbox() {
        inboxMessageRepository.deleteAll();
    }

    @Test
    void requestPersistsDecodedPayloadAndKafkaHeadersThenAcknowledgesOffset() throws Exception {
        String messageKey = "request-" + UUID.randomUUID();
        String payload = """
                {"user":"user-7","tasks":{"finished":[{"title":"Done","body":"Details","status":"DONE"}],"unfinished":[{"title":"Next","body":"More details","status":"TODO"}]},"messageKey":"%s"}
                """.formatted(messageKey).strip();
        var metadata = kafkaTemplate.send(requestRecord(messageKey, payload)).get(10, TimeUnit.SECONDS)
                .getRecordMetadata();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            var optional = inboxMessageRepository.findByEventTypeAndMessageKey(
                    EventType.LLM_SUMMARIZE, messageKey
            );

            assertThat(optional).isPresent();

            var inboxMessage = optional.orElseThrow();

            assertThat(inboxMessage.getCorrelationId()).isEqualTo(CORRELATION_ID);
            assertThat(inboxMessage.getReplyTopic()).isEqualTo(REPLY_TOPIC);
            assertThat(inboxMessage.getStatus()).isEqualTo(InboxMessage.Status.RECEIVED);
            assertThat(jsonMapper.readTree(inboxMessage.getPayload()))
                    .isEqualTo(jsonMapper.readTree(payload));
        });

        TopicPartition topicPartition = new TopicPartition(metadata.topic(), metadata.partition());
        try (AdminClient adminClient = AdminClient.create(Map.of(
                BOOTSTRAP_SERVERS_CONFIG, kafkaConnectionDetails.getBootstrapServers()
        ))) {
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                var offsets = adminClient.listConsumerGroupOffsets(GROUP_ID)
                        .partitionsToOffsetAndMetadata().get(5, TimeUnit.SECONDS);
                assertThat(offsets).containsKey(topicPartition);
                assertThat(offsets.get(topicPartition).offset()).isGreaterThan(metadata.offset());
            });
        }
    }

    @Test
    void requestDoesNotCreateDuplicateInboxEntryForRepeatedMessageKey() throws Exception {
        String messageKey = "duplicate-" + UUID.randomUUID();
        String payload = """
                {"user":"user-9","tasks":{"finished":[],"unfinished":[]},"messageKey":"%s"}
                """.formatted(messageKey).strip();

        kafkaTemplate.send(requestRecord(messageKey, payload)).get(10, TimeUnit.SECONDS);
        var secondMetadata = kafkaTemplate.send(requestRecord(messageKey, payload))
                .get(10, TimeUnit.SECONDS).getRecordMetadata();

        assertOffsetCommitted(secondMetadata);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(inboxMessageRepository.findAll()).filteredOn(
                message -> message.getEventType() == EventType.LLM_SUMMARIZE
                        && message.getMessageKey().equals(messageKey)
        ).hasSize(1));
    }

    private ProducerRecord<String, Object> requestRecord(String key, String payload) {
        var record = new ProducerRecord<String, Object>(
                RpcKafkaTopics.RPC_SUMMARIZATION_REQUEST.getTopic(), key, jsonMapper.readTree(payload)
        );
        record.headers().add(new RecordHeader(
                KafkaHeaders.CORRELATION_ID, CORRELATION_ID.getBytes(StandardCharsets.UTF_8)
        ));
        record.headers().add(new RecordHeader(
                KafkaHeaders.REPLY_TOPIC, REPLY_TOPIC.getBytes(StandardCharsets.UTF_8)
        ));
        return record;
    }

    private void assertOffsetCommitted(RecordMetadata metadata) {
        TopicPartition topicPartition = new TopicPartition(metadata.topic(), metadata.partition());
        try (AdminClient adminClient = AdminClient.create(Map.of(
                BOOTSTRAP_SERVERS_CONFIG, kafkaConnectionDetails.getBootstrapServers()
        ))) {
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                var offsets = adminClient.listConsumerGroupOffsets(GROUP_ID)
                        .partitionsToOffsetAndMetadata().get(5, TimeUnit.SECONDS);
                assertThat(offsets).containsKey(topicPartition);
                assertThat(offsets.get(topicPartition).offset()).isGreaterThan(metadata.offset());
            });
        }
    }
}
