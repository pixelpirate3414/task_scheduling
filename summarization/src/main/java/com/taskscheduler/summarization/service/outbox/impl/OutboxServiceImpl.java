package com.taskscheduler.summarization.service.outbox.impl;

import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.exception.OutboxMessageNotFoundException;
import com.taskscheduler.summarization.repository.OutboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.OutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OutboxServiceImpl implements OutboxService {

    private final OutboxMessageRepository outboxMessageRepository;

    @Override
    @Transactional
    public OutboxMessage save(String correlationId, String destination, String messageKey, String payload) {
        outboxMessageRepository.saveIfAbsent(correlationId, destination, messageKey, payload);

        var message = outboxMessageRepository.findByDestinationAndMessageKey(destination, messageKey);

        return message.orElseThrow(
                () -> new OutboxMessageNotFoundException(
                        "Outbox message not found: destination=" + destination
                                + ", messageKey=" + messageKey
                )
        );
    }

    @Transactional
    @Override
    public List<OutboxMessage> claimBatchForProcess(int batchSize) {
        var messages = outboxMessageRepository.claimBatchForProcess(batchSize);
        messages.forEach(OutboxMessage::inWork);
        return messages;
    }

    @Override
    @Transactional
    public OutboxMessage markPublished(String destination, String messageKey) {
        OutboxMessage message = outboxMessageRepository.findForUpdate(destination, messageKey)
                .orElseThrow(() -> new OutboxMessageNotFoundException("Outbox message not found: destination=" + destination + ", messageKey=" + messageKey));
        message.publish();
        outboxMessageRepository.save(message);
        return message;
    }

    @Transactional
    @Override
    public OutboxMessage retry(String destination, String messageKey) {
        OutboxMessage message = findRequiredForUpdate(destination, messageKey);
        message.retry();
        outboxMessageRepository.save(message);
        return message;
    }

    private OutboxMessage findRequiredForUpdate(String destination, String messageKey) {
        return outboxMessageRepository.findForUpdate(destination, messageKey)
                .orElseThrow(() -> new OutboxMessageNotFoundException("Outbox message not found: destination=" + destination + ", messageKey=" + messageKey));
    }
}
