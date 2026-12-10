package com.taskscheduler.summarization.service.outbox;

import com.taskscheduler.summarization.entity.OutboxMessage;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface OutboxService {

    OutboxMessage save(String correlationId, String destination, String messageKey, String payload);

    @Transactional
    List<OutboxMessage> claimBatchForProcess(int batchSize);

    OutboxMessage markPublished(String destination, String messageKey);

    @Transactional
    OutboxMessage retry(String destination, String messageKey);
}
