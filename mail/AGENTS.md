# Mail Project Context

## Microservice Purpose

`mail` is the email delivery service in the task scheduling platform. Its intended role is to deliver email notifications requested by other platform components. The current source code is only a Spring Boot application scaffold; email delivery endpoints, message consumers, and delivery workflows have not been implemented yet.

## Technology Stack

- Java 25 (Gradle toolchain), Gradle Kotlin DSL.
- Spring Boot 4.2.0.
- Spring MVC for HTTP endpoints, Spring Data JPA and Liquibase for persistence, Spring Kafka for messaging, and Spring Mail for email delivery.
- PostgreSQL as the configured runtime database driver.
- Testcontainers dependencies for PostgreSQL and Kafka tests.

Dependencies indicate available integration technologies; they do not imply that corresponding application behavior is already configured or implemented.

## Responsibilities

The service is intended to own email delivery. Keep mail composition and delivery concerns within this service and avoid coupling its internals to other services. Inspect existing integration contracts before implementing communication with another service.

At present, the application contains only its Spring Boot entry point and the application name configuration. No HTTP API, Kafka listener, persistence model, Liquibase changes, or email sending workflow is currently defined.

## Architecture

The application entry point is `com.taskscheduler.mail.MailApplication`. As the service is currently a scaffold, no application layers or package conventions beyond this entry point have been established. Follow patterns present in the service when they are introduced, and keep changes focused on the mail service's ownership boundary.

## Configuration and Entry Points

- Main configuration: `src/main/resources/application.yaml` (currently sets `spring.application.name: mail`).
- Liquibase master changelog: `src/main/resources/changelog/db.changelog-master.yaml` (currently includes `db/changelog/changes`; no changesets are present yet).
- Application entry point: `src/main/java/com/taskscheduler/mail/MailApplication.java`.
- Build and dependency configuration: `build.gradle.kts`.

Do not add credentials or other secrets to configuration files. Use the repository's established configuration conventions when adding external service settings.
