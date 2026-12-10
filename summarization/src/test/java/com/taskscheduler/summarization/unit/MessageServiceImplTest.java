package com.taskscheduler.summarization.unit;

import com.taskscheduler.summarization.client.KafkaSummarizationClient;
import com.taskscheduler.summarization.dto.response.LLMSummarizeResponse;
import com.taskscheduler.summarization.dto.response.SummarizeResponse;
import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
import com.taskscheduler.summarization.entity.LLMRequest;
import com.taskscheduler.summarization.entity.OutboxMessage;
import com.taskscheduler.summarization.service.outbox.InboxService;
import com.taskscheduler.summarization.service.outbox.OutboxService;
import com.taskscheduler.summarization.service.summarization.SummarizationService;
import com.taskscheduler.summarization.service.summarization.impl.MessageServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock private InboxService inboxService;
    @Mock private OutboxService outboxService;
    @Mock private SummarizationService summarizationService;
    @Mock private KafkaSummarizationClient kafkaClient;
    @Mock private ExecutorService executor;
    @Mock private TransactionTemplate transactionTemplate;
    @Mock private JsonMapper jsonMapper;

    @InjectMocks private MessageServiceImpl messageService;

    @BeforeEach
    void runAsyncAndTransactionalCallbacksImmediately() {
        lenient().doAnswer(invocation -> {
            Runnable task = invocation.getArgument(0);
            task.run();
            return null;
        }).when(executor).execute(any(Runnable.class));

        lenient().doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());

        lenient().when(jsonMapper.writeValueAsString(any()))
                .thenReturn("{\"username\":\"Ada\",\"report\":\"Report\"}");
    }

    @Test
    void processInboxDoesNothingWhenClaimedBatchIsEmpty() {
        when(inboxService.claimBatchForProcess(5)).thenReturn(List.of());

        messageService.processInbox(5);

        verifyNoInteractions(summarizationService, outboxService);
    }

    @Test
    void processInboxCompletesMessageAndWritesOutboxOnSuccess() {
        InboxMessage message = inboxMessage();
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(message));
        when(summarizationService.saveRequest(anyString())).thenReturn(requestWithId(42L));
        when(summarizationService.performRequest(42L)).thenReturn(new LLMSummarizeResponse("Ada", "Report"));

        messageService.processInbox(1);

        verify(summarizationService).performRequest(42L);
        verify(summarizationService).writeResponse(42L, "Report");
        verify(inboxService).complete(EventType.LLM_SUMMARIZE, "message-1");
        verify(outboxService).save(eq("correlation-1"), eq("reply-topic"), eq("message-1"), anyString());
        verify(inboxService, never()).retry(any(), anyString());
    }

    @Test
    void processInboxStopsWhenPreparingRequestFails() {
        InboxMessage message = inboxMessage();
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(message));
        when(summarizationService.saveRequest(anyString())).thenThrow(new IllegalStateException("db failure"));

        messageService.processInbox(1);

        verify(summarizationService, never()).performRequest(anyLong());
        verifyNoInteractions(outboxService);
    }

    @Test
    void processInboxRetriesWhenLlmFails() {
        InboxMessage message = inboxMessage();
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(message));
        when(summarizationService.saveRequest(anyString())).thenReturn(requestWithId(42L));
        when(summarizationService.performRequest(42L)).thenThrow(new IllegalStateException("llm failure"));

        messageService.processInbox(1);

        verify(inboxService).retry(EventType.LLM_SUMMARIZE, "message-1");
        verify(inboxService, never()).complete(any(), anyString());
        verifyNoInteractions(outboxService);
    }

    @Test
    void processInboxRetriesWhenFinalizationFails() {
        InboxMessage message = inboxMessage();
        when(inboxService.claimBatchForProcess(1)).thenReturn(List.of(message));
        when(summarizationService.saveRequest(anyString())).thenReturn(requestWithId(42L));
        when(summarizationService.performRequest(42L)).thenReturn(new LLMSummarizeResponse("Ada", "Report"));
        org.mockito.Mockito.doThrow(new IllegalStateException("write failed"))
                .when(summarizationService).writeResponse(42L, "Report");

        messageService.processInbox(1);

        verify(inboxService).retry(EventType.LLM_SUMMARIZE, "message-1");
        verifyNoInteractions(outboxService);
    }

    @Test
    void processOutboxDoesNothingWhenClaimedBatchIsEmpty() {
        when(outboxService.claimBatchForProcess(3)).thenReturn(List.of());

        messageService.processOutbox(3);

        verifyNoInteractions(kafkaClient);
    }

    @Test
    void processOutboxPublishesAndMarksMessageOnSuccess() {
        OutboxMessage message = new OutboxMessage("reply-topic", "correlation-1", "message-1",
                "{\"username\":\"Ada\",\"report\":\"Report\"}");
        message.inWork();
        when(outboxService.claimBatchForProcess(1)).thenReturn(List.of(message));
        when(jsonMapper.readValue(message.getPayload(), SummarizeResponse.class))
                .thenReturn(new SummarizeResponse("Ada", "Report"));
        when(kafkaClient.publish(eq("reply-topic"), eq("correlation-1"), eq("message-1"), any()))
                .thenReturn(CompletableFuture.completedFuture(null));

        messageService.processOutbox(1);

        verify(outboxService).markPublished("reply-topic", "message-1");
        verify(outboxService, never()).retry(anyString(), anyString());
    }

    @Test
    void processOutboxRetriesMalformedPayloadAndPublishFailure() {

        OutboxMessage malformed = new OutboxMessage("reply-topic", "correlation-1", "bad-json", "not-json");
        malformed.inWork();
        OutboxMessage failed = new OutboxMessage("reply-topic", "correlation-1", "send-failure", "{} ");
        failed.inWork();
        when(outboxService.claimBatchForProcess(2)).thenReturn(List.of(malformed, failed));
        when(jsonMapper.readValue("not-json", SummarizeResponse.class))
                .thenThrow(new IllegalArgumentException("Malformed JSON"));
        when(jsonMapper.readValue("{} ", SummarizeResponse.class))
                .thenReturn(new SummarizeResponse("Ada", "Report"));
        when(kafkaClient.publish(eq("reply-topic"), eq("correlation-1"), eq("send-failure"), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Kafka unavailable")));

        messageService.processOutbox(2);

        verify(outboxService).retry("reply-topic", "bad-json");
        verify(outboxService).retry("reply-topic", "send-failure");
        verify(outboxService, never()).markPublished(anyString(), anyString());
    }

    private InboxMessage inboxMessage() {
        InboxMessage message = new InboxMessage(EventType.LLM_SUMMARIZE, "message-1", "{}", "correlation-1", "reply-topic");
        message.inWork();
        return message;
    }

    private LLMRequest requestWithId(Long id) {
        var request = new LLMRequest("{}", LLMRequest.Type.SUMMARIZATION_REPORT);
        ReflectionTestUtils.setField(request, "id", id);
        return request;
    }
}
