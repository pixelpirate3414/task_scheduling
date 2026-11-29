package com.taskscheduler.summarization.entity;

import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_messages")
@Getter
public class OutboxMessage {

    public enum Status { PENDING, PUBLISHED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "correlation_id", length = 255)
    private String correlationId;

    @Column(nullable = false, length = 255)
    private String destination;

    @Column(name = "message_key", nullable = false, length = 255)
    private String messageKey;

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

    public OutboxMessage(String destination, String messageKey, String payload) {
        this.destination = destination;
        this.messageKey = messageKey;
        this.payload = payload;
    }

    public void publish() {
        if (this.status == Status.PUBLISHED) {
            throw new IllegalStateException("Cannot publish published outbox messages");
        }

        this.publishedAt = Instant.now();
        this.status = Status.PUBLISHED;
    }
}
