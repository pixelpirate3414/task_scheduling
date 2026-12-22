package com.taskscheduler.mail.service.outbox;

import com.taskscheduler.mail.dto.inbox.InboxDto;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface InboxService {
    @Transactional
    InboxDto receive(InboxIdentity identity, String payload);

    @Transactional(readOnly = true)
    Optional<InboxDto> find(InboxIdentity identity);

    @Transactional
    void complete(InboxIdentity identity);

    @Transactional
    List<InboxDto> claimBatchForProcess(int batchSize);

    @Transactional
    void retry(InboxIdentity identity);
}
