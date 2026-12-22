package com.taskscheduler.mail.service.outbox.impl;

import com.taskscheduler.mail.dto.inbox.InboxDto;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.entity.InboxMessage;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.exception.InboxMessageNotFoundException;
import com.taskscheduler.mail.mapper.InboxMessageMapper;
import com.taskscheduler.mail.repository.InboxMessageRepository;
import com.taskscheduler.mail.service.outbox.InboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InboxServiceImpl implements InboxService {

    private final InboxMessageRepository inboxMessageRepository;
    private final InboxMessageMapper mapper;

    @Override
    @Transactional
    public InboxDto receive(InboxIdentity identity, String payload) {
        EmailType emailType = identity.emailType();
        String messageKey = identity.messageKey();

        inboxMessageRepository.saveIfAbsent(messageKey, emailType.name(), payload);

        var message = inboxMessageRepository.findByEmailTypeAndMessageKey(emailType, messageKey)
                .orElseThrow(() -> new InboxMessageNotFoundException(
                        "Inbox message not found: email_type=" + emailType + ", messageKey=" + messageKey));

        return mapper.toDto(message);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InboxDto> find(InboxIdentity identity) {
        return inboxMessageRepository.findByEmailTypeAndMessageKey(identity.emailType(), identity.messageKey())
                .map(mapper::toDto);
    }

    @Override
    @Transactional
    public void complete(InboxIdentity identity) {
        InboxMessage message = findRequiredForUpdate(identity.emailType(), identity.messageKey());
        message.complete();
    }

    @Override
    @Transactional
    public List<InboxDto> claimBatchForProcess(int batchSize) {
        var messages = inboxMessageRepository.claimBatchForProcess(batchSize);
        messages.forEach(InboxMessage::inWork);
        return messages.stream()
                .map(mapper::toDto)
                .toList();
    }

    @Override
    @Transactional
    public void retry(InboxIdentity identity) {
        InboxMessage message = findRequiredForUpdate(identity.emailType(), identity.messageKey());
        message.retry();
    }

    private InboxMessage findRequiredForUpdate(EmailType emailType, String messageKey) {
        return inboxMessageRepository.findForUpdate(emailType.name(), messageKey)
                .orElseThrow(() -> new InboxMessageNotFoundException(
                        "Inbox message not found: email_type=" + emailType + ", messageKey=" + messageKey));
    }
}
