package com.taskscheduler.summarization.unit;

import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.exception.OutboxMessageNotFoundException;
import com.taskscheduler.summarization.repository.OutboxMessageRepository;
import com.taskscheduler.summarization.service.outbox.impl.OutboxServiceImpl;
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
class OutboxServiceImplTest {

    @Mock
    private OutboxMessageRepository repository;

    private OutboxServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OutboxServiceImpl(repository);
    }

    @Test
    void saveIsIdempotentAndReturnsExistingMessage() {
        var message = new OutboxMessage("reply.v1", "corr-1", "key-1", "{}");
        when(repository.findByDestinationAndMessageKey("reply.v1", "key-1")).thenReturn(Optional.of(message));

        var result = service.save("corr-1", "reply.v1", "key-1", "{}");

        assertThat(result).isSameAs(message);
        verify(repository).saveIfAbsent("corr-1", "reply.v1", "key-1", "{}");
    }

    @Test
    void saveThrowsWhenInsertedMessageCannotBeRead() {
        when(repository.findByDestinationAndMessageKey("reply.v1", "missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.save("corr-1", "reply.v1", "missing", "{}"))
                .isInstanceOf(OutboxMessageNotFoundException.class);
    }

    @Test
    void claimBatchMovesMessagesToInWork() {
        var message = new OutboxMessage("reply.v1", "corr-1", "key-1", "{}");
        when(repository.claimBatchForProcess(5)).thenReturn(List.of(message));

        var result = service.claimBatchForProcess(5);

        assertThat(result).containsExactly(message);
        assertThat(message.getStatus()).isEqualTo(OutboxMessage.Status.IN_WORK);
        assertThat(message.getLockedUntil()).isNotNull();
    }

    @Test
    void markPublishedUpdatesAndSavesMessage() {
        var message = new OutboxMessage("reply.v1", "corr-1", "key-1", "{}");
        when(repository.findForUpdate("reply.v1", "key-1")).thenReturn(Optional.of(message));

        var result = service.markPublished("reply.v1", "key-1");

        assertThat(result.getStatus()).isEqualTo(OutboxMessage.Status.PUBLISHED);
        assertThat(result.getPublishedAt()).isNotNull();
        assertThat(result.getLockedUntil()).isNull();
        verify(repository).save(message);
    }

    @Test
    void retryResetsMessageAndSavesIt() {
        var message = new OutboxMessage("reply.v1", "corr-1", "key-1", "{}");
        message.inWork();
        when(repository.findForUpdate("reply.v1", "key-1")).thenReturn(Optional.of(message));

        var result = service.retry("reply.v1", "key-1");

        assertThat(result.getStatus()).isEqualTo(OutboxMessage.Status.PENDING);
        assertThat(result.getLockedUntil()).isNull();
        verify(repository).save(message);
    }

    @Test
    void markPublishedAndRetryThrowWhenMessageDoesNotExist() {
        when(repository.findForUpdate("reply.v1", "missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markPublished("reply.v1", "missing"))
                .isInstanceOf(OutboxMessageNotFoundException.class);
        assertThatThrownBy(() -> service.retry("reply.v1", "missing"))
                .isInstanceOf(OutboxMessageNotFoundException.class);
    }
}
