package com.taskscheduler.mail.service.outbox.impl;

import com.taskscheduler.mail.entity.InboxMessage;
import com.taskscheduler.mail.exception.InboxMessageNotFoundException;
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

    @Override
    @Transactional
    public InboxMessage receive(InboxMessage.MailType mailType, String messageKey, String payload) {
        inboxMessageRepository.saveIfAbsent(mailType.name(), messageKey, payload);

        var message = inboxMessageRepository.findByEmailTypeAndMessageKey(mailType, messageKey);

        return message.orElseThrow(
                () -> new InboxMessageNotFoundException(
                        "Inbox message not found: mailType=" + mailType
                                + ", messageKey=" + messageKey
                )
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InboxMessage> find(InboxMessage.MailType mailType, String messageKey) {
        return inboxMessageRepository.findByEmailTypeAndMessageKey(mailType, messageKey);
    }

    @Override
    @Transactional
    public InboxMessage complete(InboxMessage.MailType mailType, String messageKey) {
        InboxMessage message = findRequiredForUpdate(mailType, messageKey);
        message.complete();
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
    public InboxMessage retry(InboxMessage.MailType mailType, String messageKey) {
        InboxMessage message = findRequiredForUpdate(mailType, messageKey);
        message.retry();
        return message;
    }

    private InboxMessage findRequiredForUpdate(InboxMessage.MailType mailType, String messageKey) {
        return inboxMessageRepository.findForUpdate(mailType.name(), messageKey)
                .orElseThrow(() -> new InboxMessageNotFoundException("Inbox message not found: mailType=" + mailType + ", messageKey=" + messageKey));
    }
}
