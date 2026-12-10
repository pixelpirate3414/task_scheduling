package com.taskscheduler.summarization.service.outbox;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface InboxService {

    InboxMessage receive(String correlationId, String replyTopic, EventType eventType, String messageKey, String payload);

    Optional<InboxMessage> find(EventType eventType, String messageKey);

    List<InboxMessage> claimBatchForProcess(int batchSize);

    InboxMessage complete(EventType eventType, String messageKey);

    InboxMessage retry(EventType eventType, String messageKey);
}
