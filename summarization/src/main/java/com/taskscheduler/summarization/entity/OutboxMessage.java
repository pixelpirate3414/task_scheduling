package com.taskscheduler.summarization.entity;

import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_messages")
@Getter
public class OutboxMessage {

    public enum Status { PENDING, PUBLISHED, IN_PROGRESS }

    @Id
    private UUID id;

    @Column(name = "correlation_id", length = 255)
    private String correlationId;

    @Column(nullable = false, length = 255)
    private String destination;

    @Column(name = "message_key", nullable = false, length = 255)
    private String messageKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxMessage() {}

    public OutboxMessage(String destination, String correlationId, String messageKey, String payload) {
        this.id = UUID.randomUUID();
        this.destination = destination;
        this.correlationId = correlationId;
        this.messageKey = messageKey;
        this.payload = payload;
        this.status = Status.PENDING;
        this.createdAt = Instant.now();
    }

    public void inWork() {
        if (this.status == Status.PUBLISHED) {
            throw new IllegalStateException("Cannot in-work the outbox messages after processing complete.");
        }

        if (this.status == Status.IN_PROGRESS) {
            throw new IllegalStateException("Cannot in-work the outbox messages already in progress.");
        }

        this.status = Status.IN_PROGRESS;
    }

    public void publish() {
        if (this.status == Status.PUBLISHED) {
            throw new IllegalStateException("Cannot publish published outbox messages");
        }

        this.publishedAt = Instant.now();
        this.status = Status.PUBLISHED;
    }

    public void renew() {
        if (this.status == Status.PUBLISHED) {
            throw new IllegalStateException("Cannot renew the outbox messages after processing complete.");
        }

        this.status = Status.PENDING;
    }
}
