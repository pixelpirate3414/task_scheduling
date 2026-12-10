package com.taskscheduler.summarization.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "llm_request")
@Getter
public class LLMRequest {

    public enum Type { SUMMARIZATION_REPORT }

    @Id
    @SequenceGenerator(
            name = "llm_requests_seq",
            sequenceName = "llm_requests_sequence",
            allocationSize = 50
    )
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "llm_requests_seq")
    private Long id;

    @Column(nullable = false, columnDefinition = "jsonb")
    @NotBlank
    @JdbcTypeCode(SqlTypes.JSON)
    private String request;

    @Column(columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private String response;

    @Column(name = "request_type")
    @Enumerated(EnumType.STRING)
    private Type type;

    @Column(name = "created_at", nullable = false, updatable = false)
    @NotNull
    private Instant createdAt;

    protected  LLMRequest() {}

    public LLMRequest(String request, Type type) {
        this.request = Objects.requireNonNull(request);
        this.type = Objects.requireNonNull(type);
        this.createdAt = Instant.now();
    }

    public void writeResponse(String response) {
        this.response = Objects.requireNonNull(response);
    }
}
