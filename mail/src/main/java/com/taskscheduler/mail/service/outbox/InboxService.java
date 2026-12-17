package com.taskscheduler.mail.service.outbox;

import com.taskscheduler.mail.entity.InboxMessage;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface InboxService {
    @Transactional
    InboxMessage receive(InboxMessage.MailType mailType, String messageKey, String payload);

    @Transactional(readOnly = true)
    Optional<InboxMessage> find(InboxMessage.MailType mailType, String messageKey);

    @Transactional
    InboxMessage complete(InboxMessage.MailType mailType, String messageKey);

    @Transactional
    List<InboxMessage> claimBatchForProcess(int batchSize);

    @Transactional
    InboxMessage retry(InboxMessage.MailType mailType, String messageKey);
}
