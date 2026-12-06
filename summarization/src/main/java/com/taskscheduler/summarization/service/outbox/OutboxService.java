package com.taskscheduler.summarization.service.outbox;

import com.taskscheduler.summarization.entity.OutboxMessage;

import java.util.List;

public interface OutboxService {

    OutboxMessage save(String correlationId, String destination, String messageKey, String payload);

    OutboxMessage markPublished(String destination, String messageKey);
}
