package com.taskscheduler.mail.service.email;

public interface MessageService {
    void processInbox(int batchSize);
}
