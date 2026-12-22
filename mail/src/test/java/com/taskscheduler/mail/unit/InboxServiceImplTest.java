package com.taskscheduler.mail.unit;

import com.taskscheduler.mail.dto.inbox.InboxDto;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.entity.InboxMessage;
import com.taskscheduler.mail.exception.InboxMessageNotFoundException;
import com.taskscheduler.mail.mapper.InboxMessageMapper;
import com.taskscheduler.mail.repository.InboxMessageRepository;
import com.taskscheduler.mail.service.outbox.impl.InboxServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboxServiceImplTest {

    @Mock
    private InboxMessageRepository repository;

    @Mock
    private InboxMessageMapper mapper;

    private InboxServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new InboxServiceImpl(repository, mapper);
    }

    @Test
    void receiveSavesByMessageKeyAndReturnsMappedMessage() {
        var identity = new InboxIdentity("key-1", EmailType.SUMMARIZATION_REPORT);
        var message = new InboxMessage("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        var dto = new InboxDto("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        when(repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, "key-1"))
                .thenReturn(Optional.of(message));
        when(mapper.toDto(message)).thenReturn(dto);

        var result = service.receive(identity, "{}");

        assertThat(result).isEqualTo(dto);
        verify(repository).saveIfAbsent("key-1", EmailType.SUMMARIZATION_REPORT.name(), "{}");
        verify(mapper).toDto(message);
    }

    @Test
    void receiveThrowsWhenSavedMessageCannotBeRead() {
        var identity = new InboxIdentity("missing", EmailType.SUMMARIZATION_REPORT);
        when(repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, "missing"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.receive(identity, "{}"))
                .isInstanceOf(InboxMessageNotFoundException.class);
        verify(repository).saveIfAbsent("missing", EmailType.SUMMARIZATION_REPORT.name(), "{}");
    }

    @Test
    void findReturnsMappedMessageOrEmpty() {
        var identity = new InboxIdentity("key-1", EmailType.SUMMARIZATION_REPORT);
        var message = new InboxMessage("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        var dto = new InboxDto("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        when(repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, "key-1"))
                .thenReturn(Optional.of(message));
        when(mapper.toDto(message)).thenReturn(dto);

        assertThat(service.find(identity)).contains(dto);

        when(repository.findByEmailTypeAndMessageKey(EmailType.SUMMARIZATION_REPORT, "missing"))
                .thenReturn(Optional.empty());
        assertThat(service.find(new InboxIdentity("missing", EmailType.SUMMARIZATION_REPORT))).isEmpty();
    }

    @Test
    void claimBatchMovesMessagesToInWorkAndMapsThem() {
        var message = new InboxMessage("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        var dto = new InboxDto("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        when(repository.claimBatchForProcess(5)).thenReturn(List.of(message));
        when(mapper.toDto(message)).thenReturn(dto);

        var result = service.claimBatchForProcess(5);

        assertThat(result).containsExactly(dto);
        assertThat(message.getStatus()).isEqualTo(InboxMessage.Status.IN_WORK);
        assertThat(message.getLockedUntil()).isNotNull();
    }

    @Test
    void completeMovesInWorkMessageToProcessed() {
        var identity = new InboxIdentity("key-1", EmailType.SUMMARIZATION_REPORT);
        var message = new InboxMessage("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        message.inWork();
        when(repository.findForUpdate(EmailType.SUMMARIZATION_REPORT.name(), "key-1"))
                .thenReturn(Optional.of(message));

        service.complete(identity);

        assertThat(message.getStatus()).isEqualTo(InboxMessage.Status.PROCESSED);
        assertThat(message.getProcessedAt()).isNotNull();
        assertThat(message.getLockedUntil()).isNull();
    }

    @Test
    void retryMovesInWorkMessageBackToReceived() {
        var identity = new InboxIdentity("key-1", EmailType.SUMMARIZATION_REPORT);
        var message = new InboxMessage("key-1", EmailType.SUMMARIZATION_REPORT, "{}");
        message.inWork();
        when(repository.findForUpdate(EmailType.SUMMARIZATION_REPORT.name(), "key-1"))
                .thenReturn(Optional.of(message));

        service.retry(identity);

        assertThat(message.getStatus()).isEqualTo(InboxMessage.Status.RECEIVED);
        assertThat(message.getLockedUntil()).isNull();
    }

    @Test
    void completeAndRetryThrowWhenMessageDoesNotExist() {
        var identity = new InboxIdentity("missing", EmailType.SUMMARIZATION_REPORT);
        when(repository.findForUpdate(EmailType.SUMMARIZATION_REPORT.name(), "missing"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.complete(identity))
                .isInstanceOf(InboxMessageNotFoundException.class);
        assertThatThrownBy(() -> service.retry(identity))
                .isInstanceOf(InboxMessageNotFoundException.class);
    }
}
