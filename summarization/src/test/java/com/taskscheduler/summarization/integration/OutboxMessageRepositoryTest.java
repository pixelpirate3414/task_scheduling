package com.taskscheduler.summarization.integration;

import com.taskscheduler.summarization.SummarizationApplication;
import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.repository.OutboxMessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        classes = SummarizationApplication.class,
        properties = {"spring.ai.google.genai.api-key=test-key"}
)
@Import(TestcontainersConfiguration.class)
class OutboxMessageRepositoryTest {

    @Autowired
    private OutboxMessageRepository outboxMessageRepository;

    @BeforeEach
    void cleanOutbox() {
        outboxMessageRepository.deleteAll();
    }

    @Test
    @Transactional
    void saveIfAbsentIgnoresDuplicateDestinationAndMessageKey() {
        int firstInsert = outboxMessageRepository.saveIfAbsent("corr-1", "reply.v1", "key-1", "{\"report\":\"one\"}");
        int duplicateInsert = outboxMessageRepository.saveIfAbsent("corr-2", "reply.v1", "key-1", "{\"report\":\"two\"}");

        assertThat(firstInsert).isEqualTo(1);
        assertThat(duplicateInsert).isZero();
        assertThat(outboxMessageRepository.findAll()).hasSize(1);
    }

    @Test
    @Transactional
    void findsByDestinationAndMessageKey() {
        outboxMessageRepository.saveIfAbsent("corr-1", "reply.v1", "key-1", "{}");

        var result = outboxMessageRepository.findByDestinationAndMessageKey("reply.v1", "key-1");

        assertThat(result).isPresent();
        assertThat(result.orElseThrow().getCorrelationId()).isEqualTo("corr-1");
    }

    @Test
    @Transactional
    void findsPendingBatchOnly() {
        outboxMessageRepository.saveIfAbsent("reply.v1", "corr-1", "pending-1", "{}");
        OutboxMessage published = outboxMessageRepository.save(
                new OutboxMessage("reply.v1", "corr-2", "published-1", "{}")
        );
        published.publish();
        outboxMessageRepository.flush();

        var batch = outboxMessageRepository.claimBatchForProcess(10);

        assertThat(batch).extracting(OutboxMessage::getMessageKey).containsExactly("pending-1");
    }
}
