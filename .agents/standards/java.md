# Java Coding Standards

## 1. General Principles

This document defines Java coding standards for project services. All new code and modifications to existing code must follow these guidelines.

Rules are classified as:

- **MUST** — mandatory requirement.
- **SHOULD** — preferred approach. Deviations should have a reasonable justification.
- **MAY** — optional approach, depending on the situation.

General principles:

- Prefer simple, readable, and maintainable code.
- Follow existing project conventions unless they conflict with these standards.
- Avoid unnecessary abstractions and premature generalization.
- Do not introduce additional dependencies without a clear reason.
- Keep classes focused on a single responsibility.

## 2. Java Code Conventions

- **MUST:** Follow standard Java naming conventions.
- Classes and interfaces: `PascalCase`.
- Methods and variables: `camelCase`.
- Constants: `UPPER_SNAKE_CASE`.
- **SHOULD:** Use `final` for fields that are not reassigned.
- **SHOULD:** Prefer immutable objects where practical.
- **SHOULD:** Use `Optional` primarily as a return type when absence is a meaningful result.
- **MUST NOT:** Use `Optional` for entity fields, DTO fields, or method parameters without a specific reason.
- **SHOULD:** Prefer meaningful names over abbreviations.
- **MUST NOT:** Introduce unnecessary utility classes or abstractions.

## 3. Code Quality

- **MUST:** Remove unused imports, variables, and methods.
- **MUST:** Avoid duplicated business logic.
- **SHOULD:** Keep methods small and focused.
- **SHOULD:** Prefer early returns over deeply nested conditional structures.
- **MUST NOT:** Leave temporary debugging code in committed changes.
- **SHOULD:** Use existing project libraries and patterns instead of introducing alternative solutions for the same purpose.

## 4. Applying These Standards

- Follow these standards when implementing new code.
- Avoid unrelated refactoring solely to make existing code compliant.
- Preserve established patterns when changing legacy code unless they conflict with a mandatory requirement.
- If a requirement cannot reasonably be followed, explain the reason.
