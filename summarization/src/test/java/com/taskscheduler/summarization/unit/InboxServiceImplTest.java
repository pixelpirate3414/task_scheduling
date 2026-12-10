package com.taskscheduler.summarization.unit;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.exception.InboxMessageNotFoundException;
import com.taskscheduler.summarization.repository.InboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.impl.InboxServiceImpl;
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

    private InboxServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new InboxServiceImpl(repository);
    }

    @Test
    void receiveSavesIfAbsentAndReturnsExistingMessage() {
        var message = new InboxMessage(EventType.LLM_SUMMARIZE, "key-1", "{}", "corr-1", "reply.v1");
        when(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "key-1")).thenReturn(Optional.of(message));

        var result = service.receive("corr-1", "reply.v1", EventType.LLM_SUMMARIZE, "key-1", "{}");

        assertThat(result).isSameAs(message);
        verify(repository).saveIfAbsent("corr-1", "reply.v1", EventType.LLM_SUMMARIZE.name(), "key-1", "{}");
    }

    @Test
    void receiveThrowsWhenInsertedMessageCannotBeRead() {
        when(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.receive("corr-1", "reply.v1", EventType.LLM_SUMMARIZE, "missing", "{}"))
                .isInstanceOf(InboxMessageNotFoundException.class);
    }

    @Test
    void findDelegatesToRepository() {
        var message = new InboxMessage(EventType.LLM_SUMMARIZE, "key-1", "{}");
        when(repository.findByEventTypeAndMessageKey(EventType.LLM_SUMMARIZE, "key-1")).thenReturn(Optional.of(message));

        assertThat(service.find(EventType.LLM_SUMMARIZE, "key-1")).contains(message);
    }

    @Test
    void claimBatchMovesMessagesToInProgress() {
        var message = new InboxMessage(EventType.LLM_SUMMARIZE, "key-1", "{}");
        when(repository.claimBatchForProcess(5)).thenReturn(List.of(message));

        var result = service.claimBatchForProcess(5);

        assertThat(result).containsExactly(message);
        assertThat(message.getStatus()).isEqualTo(InboxMessage.Status.IN_WORK);
        assertThat(message.getLockedUntil()).isNotNull();
    }

    @Test
    void completeUpdatesAndSavesMessage() {
        var message = new InboxMessage(EventType.LLM_SUMMARIZE, "key-1", "{}");
        message.inWork();
        when(repository.findForUpdate(EventType.LLM_SUMMARIZE.name(), "key-1")).thenReturn(Optional.of(message));

        var result = service.complete(EventType.LLM_SUMMARIZE, "key-1");

        assertThat(result.getStatus()).isEqualTo(InboxMessage.Status.PROCESSED);
        assertThat(result.getProcessedAt()).isNotNull();
        assertThat(result.getLockedUntil()).isNull();
        verify(repository).save(message);
    }

    @Test
    void retryResetsMessageAndSavesIt() {
        var message = new InboxMessage(EventType.LLM_SUMMARIZE, "key-1", "{}");
        message.inWork();
        when(repository.findForUpdate(EventType.LLM_SUMMARIZE.name(), "key-1")).thenReturn(Optional.of(message));

        var result = service.retry(EventType.LLM_SUMMARIZE, "key-1");

        assertThat(result.getStatus()).isEqualTo(InboxMessage.Status.RECEIVED);
        assertThat(result.getLockedUntil()).isNull();
        verify(repository).save(message);
    }

    @Test
    void completeAndRetryThrowWhenMessageDoesNotExist() {
        when(repository.findForUpdate(EventType.LLM_SUMMARIZE.name(), "missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.complete(EventType.LLM_SUMMARIZE, "missing"))
                .isInstanceOf(InboxMessageNotFoundException.class);
        assertThatThrownBy(() -> service.retry(EventType.LLM_SUMMARIZE, "missing"))
                .isInstanceOf(InboxMessageNotFoundException.class);
    }
}
