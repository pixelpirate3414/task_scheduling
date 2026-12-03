# AGENTS.md

# Project Overview

This project is a multi-user task scheduling platform.

It allows users to:
- Create and manage tasks in TODO format.
- Summarize task-related information using an LLM API.
- Receive email notifications through an email delivery API.

The system is organized as a set of independent services maintained in a monorepository.

## Service Map

| Service          | Responsibility                                                              | Technology         |
|------------------|-----------------------------------------------------------------------------|--------------------|
| `api/`           | Application API, user-facing operations, task management and scheduler data | Java / Spring Boot |
| `summarization/` | Summarization of information using an external LLM API                      | Java / Spring Boot |
| `scheduler/`     | Scheduling and triggering user notifications                                | Java / Spring Boot |
| `email/`         | Email notification delivery API                                             | Java / Spring Boot |

Each service owns its implementation details and should remain isolated from the internal implementation of other services.

# Agent Instructions

## 1. Instruction System

This repository uses a hierarchical, lazy-loaded instruction system.

Instructions are organized into two scopes:

- **Repository scope** — instructions applicable across the entire repository.
- **Service scope** — instructions specific to an individual service.

Each scope may contain:

- `AGENTS.md` — entry point defining instructions and context for that scope.
- `.agents/index.md` — index of additional instructions available within that scope.
- `.agents/` — domain-specific instructions organized into directories.

Additional instructions are not loaded automatically. The agent must explicitly discover and read relevant files.

## 2. Instruction Discovery and Loading

Before implementing any changes:

1. Read the repository-root `.agents/index.md`.
2. Identify the relevant services and components.
3. For each affected service:
    - Read its `AGENTS.md`, if present.
    - Read its `.agents/index.md`, if present.
4. Identify instructions relevant to the task using the applicable indexes.
5. Explicitly read all relevant instruction files before implementation.
6. Follow all applicable instructions from repository and service scopes.

Do not load all instruction files by default.

Load instructions on demand based on task scope and relevance.

An index describes available instructions and their loading conditions. It does not mean that all referenced documents must be loaded.

Do not assume that files inside `.agents/` are automatically loaded by the agent.

## 3. Instruction Hierarchy

Instructions follow a hierarchical scope model:

1. Repository-level `AGENTS.md` defines global rules and constraints.
2. Repository-level `.agents/` provides shared standards, architecture knowledge and workflows.
3. Service-level `AGENTS.md` extends repository-level instructions with service-specific requirements.
4. Service-level `.agents/` provides additional domain knowledge and service-specific workflows.

Service-level instructions may refine or extend repository-level instructions but must not silently override mandatory repository-wide constraints.

When instructions conflict:
- Follow the more restrictive applicable requirement when it does not violate a higher-level constraint.
- Do not silently resolve direct contradictions.
- Ask for clarification when a conflict materially affects implementation or correctness.

Avoid duplicating repository-wide instructions in service-level files.

## 4. Workflow Execution

The repository uses modular workflows stored in `.agents/workflows/`.

Before starting implementation:

1. Read `.agents/workflows/index.md`.
2. Identify the workflow matching the user's requested outcome.
3. Read the selected workflow instructions.
4. Load all standards, architecture and service instructions
   required by the workflow.
5. Follow the workflow phases and completion criteria.

### Workflow Isolation

- Execute one primary workflow at a time.
- Do not automatically transition between workflows.
- Do not perform activities explicitly excluded by the selected workflow.
- A subsequent workflow requires an explicit user request.
- Do not assume that completion of one workflow authorizes
  execution of another.

### Workflow Artifacts

- Follow workflow-specific artifact requirements.
- Do not overwrite existing plans or other task artifacts
  without checking their relevance.
- Keep task artifacts consistent with agreed requirements.

## 5. Implementation

- Prefer small, focused and maintainable changes.
- Follow the existing architecture and coding conventions.
- Avoid unnecessary abstractions and dependencies.
- Do not modify unrelated components.
- Preserve existing public API behavior unless a breaking change is explicitly requested.
- Add or update tests for changed behavior.
- Update documentation when externally visible behavior or architectural decisions change.

Do not introduce a new architectural pattern when an established project pattern already solves the problem.

## 6. Testing and Validation

Testing behavior is determined by the selected workflow.

Do not execute tests unless explicitly requested by the user
or explicitly authorized by the active workflow.

Do not implicitly execute tests through build or verification
commands.

Always report which tests were created, modified or executed.

## 7. Cross-Service Changes

When a task affects multiple services:

- Identify all affected services before implementation.
- Respect each service's ownership boundaries.
- Inspect existing integration contracts.
- Consider failure scenarios and partial execution.
- Preserve compatibility with existing consumers.
- Consider deployment ordering when interfaces or data formats change.
- Add or update integration and contract tests where appropriate.

Avoid making assumptions about inter-service communication mechanisms. Inspect the existing implementation first.

## 8. Security and Reliability

- Never commit secrets or credentials.
- Do not weaken authentication or authorization without explicit requirements.
- Validate user-controlled input.
- Apply appropriate error handling to external integrations.
- Avoid exposing personal or sensitive information in logs.
- Follow existing security and observability conventions.

## 9. Completion Criteria

A task is complete when:

- The requested behavior is implemented.
- Applicable instructions have been followed.
- Relevant tests have been added or updated.
- Required validation has been executed, subject to the testing restrictions.
- API and integration compatibility has been considered.
- Documentation has been updated where necessary.
- Known limitations and unresolved risks are reported.

## 10. Final Report

At the end of the task, provide a concise report containing:

- Summary of changes.
- Modified services and components.
- Tests and validation performed or not performed.
- API, database or integration changes.
- Known limitations or remaining risks.

# General Guidance

When project-specific information is missing or ambiguous:

- Inspect the existing code and configuration first.
- Prefer established project conventions over assumptions.
- Do not invent service dependencies or architecture decisions.
- Ask for clarification when a missing requirement materially affects implementation or correctness.