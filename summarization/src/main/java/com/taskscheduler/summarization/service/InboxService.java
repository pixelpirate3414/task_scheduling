package com.taskscheduler.summarization.service;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;

import java.util.List;
import java.util.Optional;

public interface InboxService {

    InboxMessage receive(String correlationId, String replyTopic, EventType eventType, String messageKey, String payload);

    Optional<InboxMessage> find(EventType eventType, String messageKey);

    List<InboxMessage> claimBatch(int batchSize);

    InboxMessage complete(EventType eventType, String messageKey);

    InboxMessage renew(EventType eventType, String messageKey);
}
