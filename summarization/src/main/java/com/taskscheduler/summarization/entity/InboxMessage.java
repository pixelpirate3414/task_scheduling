package com.taskscheduler.summarization.entity;

import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inbox_messages")
@Getter
public class InboxMessage {

    public enum Status { RECEIVED, PROCESSED, IN_PROGRESS }

    @Id
    private UUID id;

    @Column(name = "correlation_id", length = 255)
    private String correlationId;

    @Column(name = "reply_topic", length = 255)
    private String replyTopic;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 100)
    private EventType eventType;

    @Column(name = "message_key", nullable = false, length = 255)
    private String messageKey;

    @Column(nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected InboxMessage() {}

    public InboxMessage(EventType eventType, String messageKey, String payload) {
        this(eventType, messageKey, payload, null, null);
    }

    public InboxMessage(EventType eventType, String messageKey, String payload, String correlationId, String replyTopic) {
        this.eventType = eventType;
        this.messageKey = messageKey;
        this.payload = payload;
        this.correlationId = correlationId;
        this.replyTopic = replyTopic;
    }

    public void complete() {
        if (this.status == Status.PROCESSED) {
            throw new IllegalStateException("Cannot complete the inbox messages after processing complete.");
        }

        if (this.status != Status.IN_PROGRESS) {
            throw new IllegalStateException("Only in-progress messages can be completed.");
        }

        this.status = Status.PROCESSED;
        this.processedAt = Instant.now();
    }

    public void inWork() {
        if (this.status == Status.PROCESSED) {
            throw new IllegalStateException("Cannot in-work the inbox messages after processing complete.");
        }

        if (this.status == Status.IN_PROGRESS) {
            throw new IllegalStateException("Cannot in-work the inbox messages already in progress.");
        }

        this.status = Status.IN_PROGRESS;
    }

    public void renew() {
        if (this.status == Status.PROCESSED) {
            throw new IllegalStateException("Cannot renew the inbox messages after processing complete.");
        }

        this.status = Status.RECEIVED;
    }
}
