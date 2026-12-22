package com.taskscheduler.mail.controller;

import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.dto.messaging.event.SummarizeReportEmailEvent;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.service.outbox.InboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class KafkaMailController {

    private final InboxService inboxService;
    private final JsonMapper jsonMapper;

    @KafkaListener(
            topics = "#{T(com.taskscheduler.mail.config.EventKafkaTopics).EMAIL_SUMMARIZATION_REPORT_REQUEST.topic}",
            groupId = "mail-service"
    )
    public void request(@Payload SummarizeReportEmailEvent request, Acknowledgment acknowledgment) {

        inboxService.receive(
                new InboxIdentity(request.messageKey(), EmailType.SUMMARIZATION_REPORT),
                jsonMapper.writeValueAsString(request.payload())
        );

        acknowledgment.acknowledge();
    }
}
