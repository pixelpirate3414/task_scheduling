package com.taskscheduler.mail.entity;

import com.taskscheduler.mail.exception.InvalidInboxMessageStateException;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "inbox_messages")
@Getter
public class InboxMessage {

    public enum Status { RECEIVED, PROCESSED, IN_WORK }

    public enum MailType { SUMMARIZATION_REPORT }

    @Id
    private UUID id;

    @Column(name = "message_key", nullable = false, length = 255)
    private String messageKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "mail_type", nullable = false, length = 255)
    private MailType mailType;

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

    public InboxMessage(String messageKey, MailType mailType, String payload) {
        this.id = UUID.randomUUID();
        this.messageKey = messageKey;
        this.mailType = mailType;
        this.payload = payload;
        this.receivedAt = Instant.now();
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
