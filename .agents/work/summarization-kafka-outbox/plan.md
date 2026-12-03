# Plan: Kafka response outbox for summarization

## Requirements

- Add `KafkaController` in `summarization` to publish a `SummarizeResponse` to Kafka.
- Add `OutboxService` to persist a response as an `OutboxMessage`.
- Let the caller mark the outbox row published after Kafka confirms delivery.
- Add a Kafka publisher component (`KafkaController`) to publish a `SummarizeResponse`.
- Preserve the existing request/reply integration metadata and response DTO.

## Scope and affected components

- Service: `summarization` only.
- Existing `OutboxMessage` entity and Liquibase schema are present; no schema change is expected.
- Add an outbox repository and service, plus a Kafka publisher/controller component using the existing `KafkaTemplate`.
- Use the response destination supplied by the stored inbox message (`replyTopic`) and its `correlationId`; serialize `SummarizeResponse` using the existing `JsonMapper` and keep `messageKey` as the Kafka key.
- A separate service will orchestrate calls to `OutboxService` and `KafkaController`; summarization will not add its own scheduling or processing worker.
- Use the reply topic, correlation ID, and message key already stored with the inbox request when composing the response/outbox record.

## Technical decisions to confirm during implementation

- Existing `OutboxMessage` constructor does not accept `correlationId`; a focused entity constructor adjustment may be needed to persist the already-established request correlation ID.
- The requested `KafkaController` is interpreted as the Kafka producer component, since the current service has a Kafka listener named `KafkaSummarizationClient` and no HTTP controller. It will publish the stored outbox destination and response payload.
- `OutboxService` will provide transactional save and publish-state update operations. `KafkaController` will publish the response to the supplied destination with the message key and correlation ID. The caller owns orchestration and marks the row published only after Kafka confirms delivery; no retry policy or background polling mechanism is specified.

## Test contract

### Positive

- **Save response to outbox** — Preconditions: repository accepts writes. Action: call `OutboxService` with destination, correlation ID, message key, and response. Expected result: one pending `OutboxMessage` is saved with serialized `SummarizeResponse` and all routing metadata.
- **Publish response** — Preconditions: Kafka template is available. Action: call `KafkaController` with destination, correlation ID, message key, and `SummarizeResponse`. Expected result: a record is sent to the destination with the given key, response payload, and correlation header.

### Negative

- **Kafka send failure** — Preconditions: Kafka template send fails. Action: publish a response. Expected result: the returned future exposes the send failure to the caller; it is not silently swallowed.

Unit tests were added in `summarization/src/test/java/com/taskscheduler/summarization/unit/`. They use existing JUnit/Mockito dependencies and will not be executed.

## Implementation steps

1. Add repository support for saving outbox messages.
2. Implement `OutboxService` to serialize and persist response records transactionally.
3. Implement `KafkaController` with the existing Kafka template, publishing response payloads with destination, key, and correlation metadata.
4. Add unit tests for persistence mapping and Kafka record construction/failure propagation.
5. Perform static diff review. Do not run tests, builds, or the application.

## Constraints and open questions

- No changes to other services or external contracts are planned.
- No new dependencies, migrations, topic names, retries, or polling schedules are planned absent evidence in the existing code.
- A separate caller is responsible for coordinating outbox persistence and Kafka publication; no internal processing flow is present in this service yet.
