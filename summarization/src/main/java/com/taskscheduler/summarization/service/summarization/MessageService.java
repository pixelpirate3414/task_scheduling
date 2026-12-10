package com.taskscheduler.summarization.service.summarization;

public interface MessageService {

    void processInbox(int batchSize);

    void processOutbox(int batchSize);
}
