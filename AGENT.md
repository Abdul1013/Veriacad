# Working agreement for contributors and coding agents

**Track:** Advanced Backend. **Project:** Credential Verification & Revocation Platform. Read the [product requirements](docs/product-requirements.md), [SRS](docs/software-requirements.md), [system design](docs/system-design.md) and [threat model](SAFETY.md) before changing behavior.

## Clarify and record

Ask the owner when a choice changes privacy, authorization, lifecycle behavior or acceptance. Document reversible implementation assumptions. Keep expected results separate from observed results; record revision, fixture, command and recovery evidence after every meaningful run.

## Coding standards

1. Give each code file one responsibility and each function one job. Split by meaningful behavior.
2. Keep every authored code file, test, script and migration under **400 physical lines**, including comments and blanks.
3. Use descriptive domain names. Validate every trust-boundary input and define malformed, missing, oversized, empty, unavailable and retry behavior.
4. Record authored files' purpose, dependencies and direct consumers in a short header or file map. Update both sides when dependencies change.
5. Comment sparingly; explain non-obvious ordering, authorization, concurrency or recovery only.
6. Enforce authorization in code and persistence. Issuer issues; registrar records the reason, assigns a reviewer and reads the lifecycle report; only the assigned reviewer may read the private explanation; worker has only redacted event reads and case/checkpoint writes; operator owns stop/resume.
7. Define transaction, idempotency, concurrency and worker cancellation semantics. Database-enforced guarantees require PostgreSQL tests.
8. Keep signing keys outside source control. Use synthetic fixtures; avoid names, tokens and signed-file content in logs, traces and status requests.
9. Review dependencies, privileges and configuration when changed. Use versioned schema and policy changes.
10. Test through the normal API/worker path, including a positive flow, failure, empty state and permission boundary. Preserve failed attempts and corrective evidence.

## Schema and evidence changes

Every new state-changing feature must name the redacted event, actor, institution and entity it records. Add its transactional audit trigger and test rollback on failure. Keep historical migrations stable after deployment. Rehearse upgrades on quarantined data. Reconcile the PRD/SRS matrix, release evidence and recorded proof limits before updating capability claims. The auditor role has read-only API authority.

## Autonomous worker authority

An autonomous component must expose its current step and reason, emit an allowlisted redacted trace, and have an authorized durable stop control. Test queued and in-flight work, late results, restart while stopped and explicit resume. Enforce effects in the database/code path, not through prompt text. A detector case is a review lead, never an automatic finding or revocation.

## AI-use and evidence

Record what the assistant produced, what the owner personally implemented or changed, and which check the owner independently ran. Follow the [evaluation plan](docs/evaluation-plan.md) and [feature evidence template](docs/templates/feature-evidence-template.md).

**File context** — Depends on approved product and safety requirements. Serves contributors, tests and coding agents.
