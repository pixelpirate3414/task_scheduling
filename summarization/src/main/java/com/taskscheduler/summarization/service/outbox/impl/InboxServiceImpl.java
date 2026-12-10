package com.taskscheduler.summarization.service.outbox.impl;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.exception.InboxMessageNotFoundException;
import com.taskscheduler.summarization.repository.InboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.InboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InboxServiceImpl implements InboxService {

    private final InboxMessageRepository inboxMessageRepository;

    @Override
    @Transactional
    public InboxMessage receive(String correlationId, String replyTopic, EventType eventType, String messageKey, String payload) {
        inboxMessageRepository.saveIfAbsent(correlationId, replyTopic, eventType.name(), messageKey, payload);

        var message = inboxMessageRepository.findByEventTypeAndMessageKey(eventType, messageKey);

        return message.orElseThrow(
                () -> new InboxMessageNotFoundException(
                        "Inbox message not found: eventType=" + eventType
                                + ", messageKey=" + messageKey
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InboxMessage> find(EventType eventType, String messageKey) {
        return inboxMessageRepository.findByEventTypeAndMessageKey(eventType, messageKey);
    }

    @Override
    @Transactional
    public InboxMessage complete(EventType eventType, String messageKey) {
        InboxMessage message = findRequiredForUpdate(eventType, messageKey);
        message.complete();
        inboxMessageRepository.save(message);
        return message;
    }

    @Override
    @Transactional
    public List<InboxMessage> claimBatchForProcess(int batchSize) {
        var messages = inboxMessageRepository.claimBatchForProcess(batchSize);
        messages.forEach(InboxMessage::inWork);
        return messages;
    }

    @Override
    @Transactional
    public InboxMessage retry(EventType eventType, String messageKey) {
        InboxMessage message = findRequiredForUpdate(eventType, messageKey);
        message.retry();
        inboxMessageRepository.save(message);
        return message;
    }

    private InboxMessage findRequiredForUpdate(EventType eventType, String messageKey) {
        return inboxMessageRepository.findForUpdate(eventType.name(), messageKey)
                .orElseThrow(() -> new InboxMessageNotFoundException("Inbox message not found: eventType=" + eventType + ", messageKey=" + messageKey));
    }
}
