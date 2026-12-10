package com.taskscheduler.summarization.service.summarization;

import com.taskscheduler.summarization.dto.response.LLMSummarizeResponse;
import com.taskscheduler.summarization.entity.LLMRequest;

public interface SummarizationService {

    LLMRequest saveRequest(String request);

    LLMSummarizeResponse performRequest(Long id);

    LLMRequest writeResponse(Long id, String response);
}
