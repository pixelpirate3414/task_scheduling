package com.taskscheduler.mail.integration;

import com.taskscheduler.mail.MailApplication;
import com.taskscheduler.mail.TestcontainersConfiguration;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.entity.InboxMessage;
import com.taskscheduler.mail.repository.InboxMessageRepository;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.apache.kafka.clients.consumer.ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest(classes = MailApplication.class)
@Import(TestcontainersConfiguration.class)
class KafkaMailControllerIntegrationTest {

    private static final String TOPIC = "email.send_report.v1";
    private static final String GROUP_ID = "mail-service";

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
    void requestPersistsMailDataAndAcknowledgesOffset() throws Exception {
        String messageKey = "request-" + UUID.randomUUID();
        String mailData = sampleMailData("Initial report");
        var metadata = kafkaTemplate.send(requestRecord(messageKey, mailData))
                .get(10, TimeUnit.SECONDS)
                .getRecordMetadata();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            var message = inboxMessageRepository.findByEmailTypeAndMessageKey(
                    EmailType.SUMMARIZATION_REPORT, messageKey);

            assertThat(message).isPresent();
            var stored = message.orElseThrow();
            assertThat(stored.getMessageKey()).isEqualTo(messageKey);
            assertThat(stored.getStatus()).isEqualTo(InboxMessage.Status.RECEIVED);
            assertThat(jsonMapper.readTree(stored.getPayload())).isEqualTo(jsonMapper.readTree(mailData));
        });

        assertOffsetCommitted(metadata);
    }

    @Test
    void requestDoesNotCreateDuplicateInboxEntryForRepeatedMessageKey() throws Exception {
        String messageKey = "duplicate-" + UUID.randomUUID();
        String mailData = sampleMailData("Initial report");
        var firstMetadata = kafkaTemplate.send(requestRecord(messageKey, mailData))
                .get(10, TimeUnit.SECONDS)
                .getRecordMetadata();
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(
                inboxMessageRepository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, messageKey))
                .isPresent());
        assertOffsetCommitted(firstMetadata);

        String duplicateMailData = sampleMailData("Updated report");
        var duplicateMetadata = kafkaTemplate.send(requestRecord(messageKey, duplicateMailData))
                .get(10, TimeUnit.SECONDS)
                .getRecordMetadata();

        assertOffsetCommitted(duplicateMetadata);
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            var stored = inboxMessageRepository.findByEmailTypeAndMessageKey(
                    EmailType.SUMMARIZATION_REPORT, messageKey).orElseThrow();
            assertThat(jsonMapper.readTree(stored.getPayload())).isEqualTo(jsonMapper.readTree(mailData));
            assertThat(inboxMessageRepository.findAll()).filteredOn(message ->
                    message.getEmailType() == EmailType.SUMMARIZATION_REPORT
                            && message.getMessageKey().equals(messageKey)).hasSize(1);
        });
    }

    private ProducerRecord<String, Object> requestRecord(String messageKey, String mailData) {
        String event = """
                {"messageKey":"%s","payload":%s}
                """.formatted(messageKey, mailData);
        return new ProducerRecord<>(TOPIC, messageKey, event);
    }

    private String sampleMailData(String resume) {
        return """
                {
                  "recipientEmail":"user@example.com",
                  "periodStart":"2026-12-01",
                  "periodEnd":"2026-12-22",
                  "totalTasks":2,
                  "finishedTasks":1,
                  "unfinishedTasks":1,
                  "completionPercentage":50,
                  "report":{
                    "resume":"%s",
                    "mainAchievement":"Finished a task",
                    "finished":[{"title":"Finished","body":"Task details"}],
                    "unfinished":[{"title":"Next","body":"Upcoming task"}],
                    "overdue":[],
                    "recommendations":["Plan the next task"]
                  }
                }
                """.formatted(resume).strip();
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
