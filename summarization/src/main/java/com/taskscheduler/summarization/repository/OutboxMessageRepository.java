package com.taskscheduler.summarization.repository;

import com.taskscheduler.summarization.entity.OutboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxMessageRepository extends JpaRepository<OutboxMessage, UUID> {

    @Modifying
    @Query(value = """
        INSERT INTO outbox_messages (
            correlation_id,
            destination,
            message_key,
            payload
        )
        VALUES (
            :correlationId,
            :destination,
            :messageKey,
            CAST(:payload AS jsonb)
        )
        ON CONFLICT (destination, message_key) DO NOTHING
    """, nativeQuery = true)
    int saveIfAbsent(
            @Param("correlationId") String correlationId,
            @Param("destination") String destination,
            @Param("messageKey") String messageKey,
            @Param("payload") String payload
    );

    Optional<OutboxMessage> findByDestinationAndMessageKey(String destination, String messageKey);

    @Query(value = """
        SELECT *
        FROM outbox_messages
        WHERE
            status = 'PENDING'
            OR (
                status = 'IN_WORK'
                AND locked_until <= NOW()
            )
        ORDER BY created_at
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
    """, nativeQuery = true)
    List<OutboxMessage> claimBatchForProcess(@Param("batchSize") int batchSize);

    @Query(value = """
        SELECT *
        FROM outbox_messages
        WHERE destination = :destination
            AND message_key = :messageKey
        FOR UPDATE
    """, nativeQuery = true)
    Optional<OutboxMessage> findForUpdate(@Param("destination") String destination, @Param("messageKey") String messageKey);
}
