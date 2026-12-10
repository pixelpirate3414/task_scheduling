package com.taskscheduler.summarization.service.summarization.impl;

import com.taskscheduler.summarization.client.LLMClient;
import com.taskscheduler.summarization.dto.request.LLMSummarizeRequest;
import com.taskscheduler.summarization.dto.response.LLMSummarizeResponse;
import com.taskscheduler.summarization.entity.LLMRequest;
import com.taskscheduler.summarization.exception.SummarizationRequestNotFoundException;
import com.taskscheduler.summarization.repository.LLMRequestRepository;
import com.taskscheduler.summarization.service.summarization.SummarizationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SummarizationServiceImpl implements SummarizationService {

    private final LLMRequestRepository requestRepository;
    private final LLMClient llmClient;

    @Override
    @Transactional
    public LLMRequest saveRequest(String request) {
        LLMRequest req = new LLMRequest(request, LLMRequest.Type.SUMMARIZATION_REPORT);

        return requestRepository.save(req);
    }

    @Override
    public LLMSummarizeResponse performRequest(Long id){
        var request = findRequiredForUpdate(id);

        return llmClient.generate(new LLMSummarizeRequest(request.getRequest()));
    }

    @Override
    @Transactional
    public LLMRequest writeResponse(Long id, String response) {
        var request = findRequiredForUpdate(id);
        request.writeResponse(response);
        return requestRepository.save(request);
    }

    private LLMRequest findRequiredForUpdate(Long id) {
        return requestRepository.findForUpdate(id).orElseThrow(
                () -> new SummarizationRequestNotFoundException(id)
        );
    }
}
