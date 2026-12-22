package com.taskscheduler.mail.util.scheduler;

import com.taskscheduler.mail.service.email.MessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@EnableScheduling
@Component
@RequiredArgsConstructor
public class MessageScheduler {

    private final MessageService messageService;

    @Scheduled(fixedRate = 1000)
    public void processInbox(){
        messageService.processInbox(100);
    }
}
