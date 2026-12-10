package com.taskscheduler.summarization.service.summarization.impl;

import com.taskscheduler.summarization.client.KafkaSummarizationClient;
import com.taskscheduler.summarization.dto.response.LLMSummarizeResponse;
import com.taskscheduler.summarization.dto.response.SummarizeResponse;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.service.outbox.InboxService;
import com.taskscheduler.summarization.service.outbox.OutboxService;
import com.taskscheduler.summarization.service.summarization.MessageService;
import com.taskscheduler.summarization.service.summarization.SummarizationService;
import com.taskscheduler.summarization.util.LLMUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

@Service
@RequiredArgsConstructor
@Slf4j
public class MessageServiceImpl implements MessageService {

    private final InboxService inboxService;
    private final OutboxService outboxService;
    private final SummarizationService summarizationService;
    private final TransactionTemplate transactionTemplate;
    private final JsonMapper jsonMapper;
    private final KafkaSummarizationClient kafkaClient;
    private final ExecutorService executor;

    @Override
    public void processInbox(int batchSize) {
        var messages = inboxService.claimBatchForProcess(batchSize);

        if (messages.isEmpty()) {
            log.info("No Inbox messages found");
            return;
        }

        messages.forEach(this::processInboxMessage);
    }

    private void processInboxMessage(InboxMessage message) {
        Long requestId;
        try {
            requestId = summarizationService.saveRequest(LLMUtils.buildPrompt(message.getPayload())).getId();
        } catch (Exception ex) {
            log.error("Failed to prepare summarization request for eventType={}, messageKey={}",
                    message.getEventType(),
                    message.getMessageKey(),
                    ex);
            return;
        }

        CompletableFuture.supplyAsync(() -> summarizationService.performRequest(requestId), executor)
                .thenAccept(response -> finalizeInbox(requestId, message, response))
                .exceptionally(ex -> {
                    log.error("Failed to process InboxMessage, messageKey={}", message.getMessageKey(), ex);
                    inboxService.retry(message.getEventType(), message.getMessageKey());
                    return null;
                });
    }

    private void finalizeInbox(Long requestId, InboxMessage message, LLMSummarizeResponse response) {
        try {
            String payload = jsonMapper.writeValueAsString(response);

            transactionTemplate.executeWithoutResult(_ -> {
                summarizationService.writeResponse(requestId, response.report());
                inboxService.complete(message.getEventType(), message.getMessageKey());
                outboxService.save(
                        message.getCorrelationId(),
                        message.getReplyTopic(),
                        message.getMessageKey(),
                        payload
                );
            });
        } catch (Exception ex) {
            log.error("Failed to process InboxMessage, messageKey={}", message.getMessageKey(), ex);
            inboxService.retry(message.getEventType(), message.getMessageKey());
        }
    }

    @Override
    public void processOutbox(int batchSize) {
        var messages = outboxService.claimBatchForProcess(batchSize);

        if (messages.isEmpty()) {
            log.info("No Outbox messages found");
            return;
        }

        messages.forEach(this::processOutboxMessage);
    }

    private void processOutboxMessage(OutboxMessage message) {
        try {
            SummarizeResponse response = jsonMapper.readValue(message.getPayload(), SummarizeResponse.class);

            kafkaClient.publish(
                            message.getDestination(),
                            message.getCorrelationId(),
                            message.getMessageKey(),
                            response)
                    .thenAccept(_ -> outboxService.markPublished(message.getDestination(), message.getMessageKey()))
                    .whenComplete((_, ex) -> {
                        if (ex != null) {
                            log.error("Failed to process outbox message, messageKey={}", message.getMessageKey(), ex);
                            //@Transactional FOR UPDATE
                            outboxService.retry(message.getDestination(), message.getMessageKey());
                        }
                    });
        } catch (Exception ex) {
            log.error("Failed to process outbox message, messageKey={}", message.getMessageKey(), ex);
            outboxService.retry(message.getDestination(), message.getMessageKey());
        }
    }
}
