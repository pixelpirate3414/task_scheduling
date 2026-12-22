package com.taskscheduler.mail.repository;

import com.taskscheduler.mail.entity.EmailType;
import com.taskscheduler.mail.entity.InboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InboxMessageRepository extends JpaRepository<InboxMessage, UUID> {

    @Modifying
    @Query(value = """
        INSERT INTO inbox_messages (
            message_key,
            email_type,
            payload
        )
        VALUES (
            :messageKey,
            :emailType,
            CAST(:payload AS jsonb)
        )
        ON CONFLICT (email_type, message_key) DO NOTHING
    """, nativeQuery = true)
    int saveIfAbsent(
            @Param("messageKey") String messageKey,
            @Param("emailType") String emailType,
            @Param("payload") String payload);

    Optional<InboxMessage> findByEmailTypeAndMessageKey(EmailType emailType, String messageKey);

    @Query(value = """
        SELECT *
        FROM inbox_messages
        WHERE email_type = :emailType
            AND message_key = :messageKey
        FOR UPDATE
    """, nativeQuery = true)
    Optional<InboxMessage> findForUpdate(@Param("emailType") String emailType, @Param("messageKey") String messageKey);

    @Query(value = """
        SELECT *
        FROM inbox_messages
        WHERE
            status = 'RECEIVED'
            OR (
                status = 'IN_WORK'
                AND locked_until <= NOW()
            )
        ORDER BY received_at
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
    """, nativeQuery = true)
    List<InboxMessage> claimBatchForProcess(@Param("batchSize") int batchSize);
}
