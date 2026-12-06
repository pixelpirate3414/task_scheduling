package com.taskscheduler.summarization.service.outbox.impl;

import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.repository.OutboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.OutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
                () -> new IllegalArgumentException(
                        "Outbox message not found: destination=" + destination
                                + ", messageKey=" + messageKey
                )
        );
    }

    @Override
    @Transactional
    public OutboxMessage markPublished(String destination, String messageKey) {
        OutboxMessage message = outboxMessageRepository.findForUpdate(destination, messageKey)
                .orElseThrow(() -> new IllegalArgumentException("Outbox message not found: " + messageKey));
        message.publish();
        return message;
    }
}
