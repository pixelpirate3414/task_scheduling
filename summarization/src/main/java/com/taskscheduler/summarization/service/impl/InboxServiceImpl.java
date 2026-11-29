package com.taskscheduler.summarization.service.impl;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.repository.InboxMessageRepository;
import com.taskscheduler.summarization.service.InboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class InboxServiceImpl implements InboxService {

    private final InboxMessageRepository inboxMessageRepository;

    @Override
    @Transactional
    public InboxMessage receive(String correlationId, String replyTopic, EventType eventType, String messageKey, String payload) {
        inboxMessageRepository.saveIfAbsent(correlationId, replyTopic, eventType.name(), messageKey, payload);

        var message = inboxMessageRepository.findByEventTypeAndMessageKey(eventType, messageKey);

        return message.orElseThrow(
                () -> new IllegalArgumentException(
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
    public List<InboxMessage> claimBatch(int batchSize) {
        var messages = inboxMessageRepository.findBatchForProcess(100);
        messages.forEach(InboxMessage::inWork);

        return messages;
    }

    @Override
    @Transactional
    public InboxMessage complete(EventType eventType, String messageKey) {
        InboxMessage message = findRequiredForUpdate(eventType, messageKey);
        message.complete();
        return message;
    }

    @Override
    @Transactional
    public InboxMessage renew(EventType eventType, String messageKey) {
        InboxMessage message = findRequiredForUpdate(eventType, messageKey);
        message.renew();
        return message;
    }

    private InboxMessage findRequiredForUpdate(EventType eventType, String messageKey) {
        return inboxMessageRepository.findForUpdate(eventType, messageKey)
                .orElseThrow(() -> new IllegalArgumentException("Inbox message not found"));
    }
}
