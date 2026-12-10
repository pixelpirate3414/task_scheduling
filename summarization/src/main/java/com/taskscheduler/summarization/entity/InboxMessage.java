package com.taskscheduler.summarization.entity;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.taskscheduler.summarization.exception.InvalidInboxMessageStateException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "inbox_messages")
@Getter
public class InboxMessage {

    public enum Status { RECEIVED, PROCESSED, IN_WORK }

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
    @JdbcTypeCode(SqlTypes.JSON)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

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
        this.lockedUntil = null;
    }

    public void complete() {
        if (this.status == Status.PROCESSED) {
            throw new InvalidInboxMessageStateException("Cannot complete the inbox messages after processing complete.");
        }

        if (this.status != Status.IN_WORK) {
            throw new InvalidInboxMessageStateException("Only in-work messages can be completed.");
        }

        this.status = Status.PROCESSED;
        this.processedAt = Instant.now();
        this.lockedUntil = null;
    }

    public void inWork() {
        if (this.status == Status.PROCESSED) {
            throw new InvalidInboxMessageStateException("Cannot in-work the inbox messages after processing complete.");
        }

        this.status = Status.IN_WORK;
        this.lockedUntil = Instant.now().plus(2, ChronoUnit.MINUTES);
    }

    public void retry() {
        if (this.status == Status.PROCESSED) {
            throw new InvalidInboxMessageStateException("Cannot renew the inbox messages after processing complete.");
        }

        this.status = Status.RECEIVED;
        this.lockedUntil = null;
    }
}
