package com.taskscheduler.summarization.client;

import com.taskscheduler.summarization.dto.request.LLMSummarizeRequest;
import com.taskscheduler.summarization.dto.response.LLMSummarizeResponse;
import com.taskscheduler.summarization.util.LLMUtils;
import com.taskscheduler.summarization.exception.InvalidLlmResponseException;
import com.taskscheduler.summarization.exception.LlmProviderException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class LLMClient {

    private final ChatClient chatClient;

    public LLMClient(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    public LLMSummarizeResponse generate(LLMSummarizeRequest request) {
        ResponseEntity<ChatResponse, LLMSummarizeResponse> result;
        try {
            result = chatClient.prompt()
                    .system(LLMUtils.systemPrompt())
                    .user(request.prompt())
                    .call()
                    .responseEntity(
                            LLMSummarizeResponse.class,
                            ChatClient.EntityParamSpec::useProviderStructuredOutput
                    );

        } catch (Exception ex) {
            log.error("LLM generation failed");
            throw new LlmProviderException("LLM provider request failed", ex);
        }

        validateChatResponse(result.response());
        LLMSummarizeResponse parsed = result.entity();
        if (parsed == null) {
            throw new InvalidLlmResponseException("LLM returned null structured entity");
        }
        return parsed;
    }

    private void validateChatResponse(ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getResult() == null) {
            throw new InvalidLlmResponseException("LLM returned empty ChatResponse");
        }

        ChatGenerationMetadata metadata = chatResponse.getResult().getMetadata();
        String finishReason = metadata.getFinishReason() != null
                ? metadata.getFinishReason()
                : "UNKNOWN";

        if (!"STOP".equalsIgnoreCase(finishReason)) {
            log.warn("LLM finished with non-STOP finishReason={}", finishReason);
            if ("LENGTH".equalsIgnoreCase(finishReason)) {
                throw new InvalidLlmResponseException("LLM response truncated due to token limit");
            }
        }
    }
}
