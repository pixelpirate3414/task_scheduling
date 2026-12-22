package com.taskscheduler.mail.repository;

import com.taskscheduler.mail.entity.EmailMessage;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EmailMessageRepository extends JpaRepository<EmailMessage, Long> {

    @Query(value = """
        INSERT INTO email_messages (
            idempotency_key,
            sender_email,
            recipient_email,
            mail_type,
            subject,
            payload
        )
        VALUES (
            :idempotencyKey,
            :senderEmail,
            :recipientEmail,
            :emailType,
            :subject,
            CAST(:payload AS jsonb)
        )
        ON CONFLICT (idempotency_key) DO UPDATE
            SET idempotency_key = EXCLUDED.idempotency_key
        RETURNING *
    """, nativeQuery = true)
    EmailMessage saveOrReturnExisting(
            @Param("idempotencyKey") String idempotencyKey,
            @Param("senderEmail") String senderEmail,
            @Param("recipientEmail") String recipientEmail,
            @Param("emailType") String emailType,
            @Param("subject") String subject,
            @Param("payload") String payload
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailMessage> findForUpdateById(Long id);
}
