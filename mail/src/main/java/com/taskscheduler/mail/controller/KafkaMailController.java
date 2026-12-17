package com.taskscheduler.mail.controller;

import com.taskscheduler.mail.dto.request.SummarizeReportMailRequest;
import com.taskscheduler.mail.entity.InboxMessage;
import com.taskscheduler.mail.service.outbox.InboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class KafkaMailController {

    private final InboxService inboxService;
    private final JsonMapper jsonMapper;

    @KafkaListener(
            topics = "#{T(com.taskscheduler.mail.config.EventKafkaTopics).MAIL_SUMMARIZATION_REPORT_REQUEST.topic}",
            groupId = "mail-service")
    public void request(@Payload SummarizeReportMailRequest request, Acknowledgment acknowledgment) {

        inboxService.receive(
                InboxMessage.MailType.SUMMARIZATION_REPORT,
                request.messageKey(),
                jsonMapper.writeValueAsString(request)
        );

        acknowledgment.acknowledge();
    }
}
