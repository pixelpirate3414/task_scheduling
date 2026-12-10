package com.taskscheduler.summarization.entity;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import com.taskscheduler.summarization.exception.InvalidOutboxMessageStateException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "outbox_messages")
@Getter
public class OutboxMessage {

    public enum Status { PENDING, PUBLISHED, IN_WORK }

    @Id
    private UUID id;

    @Column(name = "correlation_id", length = 255)
    private String correlationId;

    @Column(nullable = false, length = 255)
    private String destination;

    @Column(name = "message_key", nullable = false, length = 255)
    private String messageKey;

    @Column(nullable = false, columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    protected OutboxMessage() {}

    public OutboxMessage(String destination, String correlationId, String messageKey, String payload) {
        this.id = UUID.randomUUID();
        this.destination = destination;
        this.correlationId = correlationId;
        this.messageKey = messageKey;
        this.payload = payload;
        this.status = Status.PENDING;
        this.createdAt = Instant.now();
        this.lockedUntil = null;
    }

    public void inWork() {
        if (this.status == Status.PUBLISHED) {
            throw new InvalidOutboxMessageStateException("Cannot in-work the outbox messages after processing complete.");
        }

        this.status = Status.IN_WORK;
        this.lockedUntil = Instant.now().plus(1, ChronoUnit.MINUTES);
    }

    public void publish() {
        if (this.status == Status.PUBLISHED) {
            throw new InvalidOutboxMessageStateException("Cannot publish published outbox messages");
        }

        this.publishedAt = Instant.now();
        this.status = Status.PUBLISHED;
        this.lockedUntil = null;
    }

    public void retry() {
        if (this.status == Status.PUBLISHED) {
            throw new InvalidOutboxMessageStateException("Cannot renew the outbox messages after processing complete.");
        }

        this.status = Status.PENDING;
        this.lockedUntil = null;
    }
}
