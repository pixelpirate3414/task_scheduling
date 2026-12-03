# Feature Development Workflow

## 1. Purpose & Principles
Defines how an AI agent analyzes, plans, implements, and statically verifies new features.
- Implement only agreed requirements; keep the user in control of scope, business rules, and major architectural/contract changes.
- Make autonomous technical decisions within project conventions and constraints without changing external behavior or contracts.
- Minimize context bloat, duplication, and unrequested changes.
- Keep `plan.md` as the single source of truth; retain it after completion.
- Modular: blocks `FD-01`–`FD-17` can be added, removed, or edited independently.

## 2. Execution Order & Global Invariants
Standard sequence: `FD-01` -> `FD-02` -> `FD-03` -> `FD-04` -> `FD-05` -> `FD-06` -> `FD-07` -> `FD-08`..`FD-13` (as applicable) -> `FD-14` -> `FD-15` -> `FD-16` -> `FD-17`.
Stop conditions override progression. Apply conditional blocks only when relevant.

**Global invariants:**
- **No test/runtime execution:** Never run tests, builds, or the app (including commands that implicitly run tests). Never claim tests passed or runtime behavior was verified.
- **No unapproved scope/requirements:** Never invent requirements, silently alter scope/behavior/contracts, or mark incomplete work as done.
- **Deduplication:** Do not copy rules already defined in `AGENTS.md` or other project instructions; reference them instead.

---

## 3. Blocks

### FD-01. Activation & Boundaries
- **Use for:** new features/capabilities, extensions of existing functionality, coordinated multi-component/multi-service feature changes.
- **Do not use for:** pure bug fixes, test runs/test-driven fixes, git/commit operations, or standalone workflows.
- **Rules:** Run one primary workflow at a time; do not silently switch workflows or merge unrelated tasks. If an unrelated task is requested mid-feature, keep it separate and clarify how to handle the unfinished feature before switching.

### FD-02. Requirements Discovery
- Inspect user requirements and relevant existing code, services, APIs, schemas, and dependencies to map scope and reuse existing conventions.
- Do not ask checklist questions when context is already sufficient, and avoid broad speculative reading.
- Stop immediately if blocked by an unknown external integration or undocumented contract.

### FD-03. Uncertainty & Clarification
- **Stop and ask** on incomplete/ambiguous/contradictory requirements, un-delegated choices, unknown external contracts, or business-behavior choices.
- Ask only minimal, specific questions needed to unblock. Update `plan.md` once answered.

### FD-04. Planning & Impact Analysis
- Analyze direct and indirect changes across code, microservices, public/internal APIs & contracts, inter-service calls, DB/migrations, config, integrations, Docker/deploy manifests, docs, and tests.
- **Cross-service & contracts:** Include all affected services and dependent changes in one feature plan. For API/contract changes, document affected consumers, compatibility, joint updates, and rollout/migration needs.

### FD-05. Plan Creation & Approval
- Store one plan at `.agents/work/<feature-name>/plan.md` (short `kebab-case` name; disambiguate on conflict). Do not split test cases or duplicate task state into extra files.
- Include: requirements, scope, affected components/services, technical decisions, dependent & contract changes, steps, test cases, constraints, and open questions.
- Present `plan.md` and **wait for explicit approval** before test design or implementation (and after revisions).

### FD-06. Test Design & Test Contract
- After `plan.md` approval, create test files in the repo and add a textual test contract to `plan.md`.
- Group cases into: **Positive**, **Boundary**, **Negative**, and **Security** (only when applicable/required by task or project rules; no separate security block).
- Each case must state: **Name**, **Preconditions**, **Action**, **Expected result**, and optional **Additional checks**.
- Share with the user for feedback; proceed if there are no objections (formal sign-off not required). Do not run tests.

### FD-07. Implementation
- Implement strictly per approved `plan.md` and test contract; keep `plan.md` synced with agreed changes.
- Reuse existing code, avoid unrequested refactoring or extra features.
- Agent may autonomously choose internal structure, helpers, and behavior-preserving technical details that fit project standards and leave APIs/contracts unchanged.

### FD-08. Cross-Service & Dependent Changes
- Implement all required changes across affected services, DB, config, integrations, and deployment within the same workflow, keeping contracts and consumers aligned.
- If a newly found change fits approved scope, implement it; if it alters scope/requirements, follow `FD-09`.

### FD-09. Scope & Requirement Changes
- **Requires user approval:** changing requirements, expected behavior, scope, public/inter-service contracts beyond plan, business rules, architectural constraints, or material changes.
- **Stop procedure:** halt affected work -> explain issue & impact -> propose options -> get user decision -> update `plan.md` & tests -> get approval for revised plan -> resume.
- **Minor clarifications:** unambiguous additions that do not alter requirements, behavior, contracts, or scope may be accepted directly with a `plan.md` update.
- **Infeasible plan:** stop, explain architectural/technical conflict, propose options, and get approval on an updated plan.

### FD-10. Code Reuse & Technical Decisions
- Prefer existing abstractions, services, integrations, utilities, and conventions; avoid duplication.
- **Unrelated existing issues (bugs, debt, style, refactors):** do not auto-fix; note in final report if unrelated, or stop and agree on a `plan.md` update if critical to the feature.
- **Modifying existing methods/classes:** check usages and impact; proceed autonomously if compatible and isolated, or stop and discuss if unintended side effects are possible.

### FD-11. File & Structural Restrictions
- Creating new files/classes/interfaces for approved work is autonomous.
- **Deleting existing files:** never without explicit user approval (even if seemingly unused/obsolete).
- **Renaming or moving existing elements (files, classes, methods, packages):** explain reason and impact, and get explicit user approval first (even during refactoring).

### FD-12. External Dependencies & Integrations
- Prefer existing dependencies.
- **New dependencies:** stop first, explain why existing ones are insufficient and what the new one does, and get explicit approval before adding.
- **Unknown external contracts:** stop immediately, ask the user, do not invent payloads/contracts, and avoid heavy speculative research.

### FD-13. Documentation
- Update docs when changes make them inaccurate; add new docs only when genuinely needed for usage, understanding, or maintenance. Keep a brief note in `plan.md`.

### FD-14. Static Verification & Correction
- Verify without running tests, builds, or code: inspect final diff against `plan.md`, test cases, required services/components, absence of unplanned changes, and no unauthorized deletes/renames/moves.
- **Technical fix (no requirement/contract/scope change):** fix autonomously and re-verify (no artificial retry cap).
- **Requirement/scope issue:** stop, explain, get approval, update `plan.md` & tests, get plan approval, then continue.
- **Blocked:** stop, explain blocker, ask for guidance.

### FD-15. Incomplete Implementation Handling
- Do not treat workflow as complete if any approved item is unfinished.
- If an item cannot be completed: list incomplete items -> explain why -> state impact -> propose next steps -> wait for user decision. Never silently shrink scope to claim completion.

### FD-16. Completion & Reporting
- **Complete only if:** all approved requirements, cross-service/dependent changes, tests, `plan.md` test contract, and static verification are done, with no unresolved blockers or unauthorized structural changes.
- **Final report** (concise): (1) Implemented functionality & services, (2) Supporting changes, (3) Created tests (explicitly note they were not executed), (4) Plan compliance, (5) Issues/limitations, (6) Additional observations (unrelated issues left untouched). State explicitly whether the workflow is complete or not.

### FD-17. Task Isolation & Plan Storage
- One directory and one `plan.md` per feature; never merge unrelated features. Do not add a mandatory scan for other unfinished plans in `.agents/work/`.
- Keep `plan.md` after completion as a historical record of requirements, approvals, scope, test contract, and implementation.

## 4. Modular Extension Rules
- **Adding a block:** define unique ID, purpose/triggers, rules/stop conditions, block dependencies, mandatory/conditional status, and impact on completion criteria.
- **Removing a block:** check dependents, clean references, keep mandatory rules covered elsewhere, and preserve execution flow.
- New blocks cannot silently weaken mandatory user approvals or the no-execution rule.