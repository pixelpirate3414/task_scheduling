package com.taskscheduler.summarization.integration;

import com.taskscheduler.summarization.SummarizationApplication;
import com.taskscheduler.summarization.dto.response.LLMSummarizeResponse;
import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.entity.LLMRequest;
import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.repository.InboxMessageRepository;
import com.taskscheduler.summarization.repository.OutboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.InboxService;
import com.taskscheduler.summarization.service.summarization.MessageService;
import com.taskscheduler.summarization.service.summarization.SummarizationService;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(
        classes = SummarizationApplication.class,
        properties = "spring.ai.google.genai.api-key=test-key"
)
@Import(TestcontainersConfiguration.class)
class MessageServiceIntegrationTest {

    @Autowired private MessageService messageService;
    @Autowired private InboxService inboxService;
    @Autowired private InboxMessageRepository inboxRepository;
    @Autowired private OutboxMessageRepository outboxRepository;
    @Autowired private KafkaConnectionDetails kafkaConnectionDetails;
    @Autowired private JsonMapper jsonMapper;

    @MockitoBean private SummarizationService summarizationService;

    @Test
    void processesInboxPersistsOutboxAndPublishesReplyToKafka() throws Exception {
        String messageKey = "message-" + UUID.randomUUID();
        String replyTopic = "reply-" + UUID.randomUUID();
        String correlationId = "correlation-" + UUID.randomUUID();
        createTopic(replyTopic);
        try (var consumer = consumer(replyTopic)) {
            var llmRequest = mock(LLMRequest.class);
            when(llmRequest.getId()).thenReturn(101L);
            when(summarizationService.saveRequest(anyString())).thenReturn(llmRequest);
            when(summarizationService.performRequest(101L))
                    .thenReturn(new LLMSummarizeResponse("Ada", "Completed work"));

            inboxService.receive(correlationId, replyTopic, EventType.LLM_SUMMARIZE, messageKey,
                    "{\"user\":\"Ada\",\"tasks\":{\"finished\":[],\"unfinished\":[]}}");
            messageService.processInbox(10);

            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                InboxMessage inbox = inboxRepository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, messageKey)
                        .orElseThrow();
                assertThat(inbox.getStatus()).isEqualTo(InboxMessage.Status.PROCESSED);
                assertThat(outboxRepository.findByDestinationAndMessageKey(replyTopic, messageKey)).isPresent();
            });

            messageService.processOutbox(10);

            var records = consumer.poll(Duration.ofSeconds(15));
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                assertThat(outboxRepository.findByDestinationAndMessageKey(replyTopic, messageKey)
                        .orElseThrow().getStatus()).isEqualTo(OutboxMessage.Status.PUBLISHED);
            });
            while (records.isEmpty()) {
                records = consumer.poll(Duration.ofSeconds(1));
            }
            var record = StreamSupport.stream(
                            records.records(replyTopic).spliterator(), false)
                    .filter(candidate -> messageKey.equals(candidate.key()))
                    .findFirst()
                    .orElseThrow();

            var payload = jsonMapper.readTree(record.value());

            assertThat(payload.get("username").asString()).isEqualTo("Ada");
            assertThat(payload.get("report").asString()).isEqualTo("Completed work");

            var correlationHeader = record.headers().lastHeader(KafkaHeaders.CORRELATION_ID);

            assertThat(correlationHeader).isNotNull();
            assertThat(new String(correlationHeader.value(), StandardCharsets.UTF_8))
                    .isEqualTo(correlationId);
        }
    }

    private void createTopic(String topic) throws Exception {
        try (var admin = AdminClient.create(Map.of(
                org.apache.kafka.clients.admin.AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafkaConnectionDetails.getBootstrapServers()
        ))) {
            admin.createTopics(List.of(new NewTopic(topic, 1, (short) 1))).all().get(10, TimeUnit.SECONDS);
        }
    }

    private KafkaConsumer<String, byte[]> consumer(String topic) {
        var properties = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaConnectionDetails.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "message-service-test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false
        );
        var consumer = new KafkaConsumer<>(properties, new StringDeserializer(), new ByteArrayDeserializer());
        consumer.subscribe(List.of(topic));
        consumer.poll(Duration.ofMillis(100));
        return consumer;
    }
}
