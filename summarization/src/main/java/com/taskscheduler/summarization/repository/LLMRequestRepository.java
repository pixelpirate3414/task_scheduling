package com.taskscheduler.summarization.repository;

import com.taskscheduler.summarization.entity.LLMRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LLMRequestRepository extends JpaRepository<LLMRequest, Long> {

    @Query(value = """
        SELECT *
        FROM llm_request
        WHERE id = :id
        FOR UPDATE
    """, nativeQuery = true)
    Optional<LLMRequest> findForUpdate(@Param("id") Long id);
}
