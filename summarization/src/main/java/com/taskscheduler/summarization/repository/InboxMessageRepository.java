package com.taskscheduler.summarization.repository;

import com.taskscheduler.summarization.entity.EventType;
import com.taskscheduler.summarization.entity.InboxMessage;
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
            correlation_id,
            reply_topic,
            event_type,
            message_key,
            payload
        )
        VALUES (
            :correlationId,
            :replyTopic,
            :eventType,
            :messageKey,
            CAST(:payload AS jsonb)
        )
        ON CONFLICT (event_type, message_key) DO NOTHING
    """, nativeQuery = true)
    int saveIfAbsent(
            @Param("correlationId") String correlationId,
            @Param("replyTopic") String replyTopic,
            @Param("eventType") String eventType,
            @Param("messageKey") String messageKey,
            @Param("payload") String payload);

    @Query(value = """
    SELECT
        current_database(),
        current_schema(),
        current_setting('search_path'),
        current_setting('transaction_isolation')
    """, nativeQuery = true)
    List<Object[]> databaseInfo();

    @Query(value = """
    SELECT COUNT(*)
    FROM inbox_messages
    WHERE event_type = :eventType
      AND message_key = :messageKey
    """, nativeQuery = true)
    long countByEventTypeAndMessageKey(
            @Param("eventType") String eventType,
            @Param("messageKey") String messageKey
    );

    Optional<InboxMessage> findByEventTypeAndMessageKey(EventType eventType, String messageKey);

    @Query(value = """
        SELECT *
        FROM inbox_messages
        WHERE event_type = :eventType
            AND message_key = :messageKey
        FOR UPDATE
    """, nativeQuery = true)
    Optional<InboxMessage> findForUpdate(@Param("eventType") EventType eventType, @Param("messageKey") String messageKey);

    @Query(value = """
        SELECT *
        FROM inbox_messages
        WHERE status = 'RECEIVED'
        ORDER BY created_at
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
    """, nativeQuery = true)
    List<InboxMessage> findBatchForProcess(@Param("batchSize") int batchSize);
}
