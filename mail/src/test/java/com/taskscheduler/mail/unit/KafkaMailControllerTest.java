package com.taskscheduler.mail.unit;

import com.taskscheduler.mail.controller.KafkaMailController;
import com.taskscheduler.mail.dto.inbox.InboxIdentity;
import com.taskscheduler.mail.dto.messaging.event.SummarizeReportEmailEvent;
import com.taskscheduler.mail.dto.report.MailData;
import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.service.outbox.InboxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class KafkaMailControllerTest {

    @Mock
    private InboxService inboxService;

    @Mock
    private Acknowledgment acknowledgment;

    private JsonMapper jsonMapper;
    private KafkaMailController controller;

    @BeforeEach
    void setUp() {
        jsonMapper = new JsonMapper();
        controller = new KafkaMailController(inboxService, jsonMapper);
    }

    @Test
    void requestStoresPayloadBeforeAcknowledging() throws Exception {
        var request = new SummarizeReportEmailEvent("key-1", sampleMailData());

        controller.request(request, acknowledgment);

        verify(inboxService).receive(
                new InboxIdentity("key-1", EmailType.SUMMARIZATION_REPORT),
                jsonMapper.writeValueAsString(request.payload())
        );
        verify(acknowledgment).acknowledge();
    }

    @Test
    void requestDoesNotAcknowledgeWhenInboxFails() {
        var request = new SummarizeReportEmailEvent("key-1", sampleMailData());
        doThrow(new IllegalStateException("Inbox unavailable"))
                .when(inboxService)
                .receive(new InboxIdentity("key-1", EmailType.SUMMARIZATION_REPORT),
                        jsonMapper.writeValueAsString(request.payload()));

        assertThatThrownBy(() -> controller.request(request, acknowledgment))
                .isInstanceOf(IllegalStateException.class);
        verify(acknowledgment, never()).acknowledge();
    }

    private MailData sampleMailData() {
        return new MailData(
                "user@example.com",
                "2026-12-01",
                "2026-12-22",
                2,
                1,
                1,
                50,
                new MailData.Report(
                        "Summary",
                        "Finished a task",
                        List.of(new MailData.Task("Finished", "Task body")),
                        List.of(new MailData.Task("Next", "Upcoming task")),
                        List.of(),
                        List.of("Plan the next task")
                )
        );
    }
}
