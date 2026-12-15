# Delivery plan and backlog · 2 December 2026

Capacity is 10–15 owner hours per week. The earlier baseline targeted a December 4 release candidate. The December 1 rebaseline reserved December 5 for recovery and hardening. Actual engineering evidence below is dated independently of planned sprint windows. The official deadline is December 7; the kickoff email gave no cutoff time.

| Sprint and window | Feature and dependency | Deliverable and acceptance | Status |
|---|---|---|---|
| 1 · Dec 1–2 | PRD/SRS, signed issuance and roster | v2 contracts, portable JWS, identical idempotent replay, one event | Implemented and tested locally |
| 2 · Dec 3 target | Employer verification, revocation and assigned review | Browser authenticity/status, atomic rationale and assignment, reviewer exclusion | Implemented early; owner review pending |
| 3 · Dec 4 target | Real verification receipts, autonomous detector and operator controls | Unattended case, distinct event IDs, mid-run cancellation, durable stop and resumed backlog | Local implementation and observed traces |
| 4 · Dec 5 target | PostgreSQL integrity and restore, host isolation | Race/rollback tests, three runtime principals, stale restore rejection and a clean recovery | Local evidence available. Owner deferred GitHub and Render publication |
| Release · Dec 6 target | Demo, PDF, reflection, submission links | One submission URL, signed-out checks and personal technical defence | Local assets in README. External link review and owner-authored verification remain open |

**Roles and review.** The owner selected the product, privacy and assignment policies and owns final acceptance. Codex implemented and ran the checks. At each review record the actual command, result, revision and personal contribution. Classify remaining work by evidence and release impact. The earlier remaining-work estimate was 23–37 hours before review; do not report that as actual effort.

**Priorities before submission.** Owner independently runs a case and reviews one error. Once the owner supplies publication targets, deploy only the public profile to the chosen free workspace, measure cold start, and check every PDF, video and source link signed out. Keep private administration off the public listener. Record release acceptance or unresolved exceptions.

File context — schedules PRD requirements, acceptance evidence and submission milestones.

## Rebaseline · 3 December 2026

The owner selected a new auditor demonstration for December 7. The local migration, auditor workflow, recording and PDFs passed their technical gates on December 3. Owner acceptance is open. The earlier sprint table records v2 delivery. Capacity remains 10–15 owner hours per week. Post-submission sprints below are ordered by dependency. Dates depend on measured velocity after capstone acceptance.

| Sprint / milestone | Feature and deliverable | Acceptance and owner |
|---|---|---|
| Dec 2–3 · Migration | Flyway upgrade of a populated v2 copy, clean bootstrap path, coverage boundary and linked requirements matrix | Developer compares credentials, decisions, queue and worker data and tests rerun. |
| Dec 3–5 · Auditor | Private proof API, role, exports and independent verifier | Auditor demonstrates first changed sequence, missing tail, denied grants and transactional rollback. |
| Dec 6–7 · Release | 3–5 minute recorded issue-to-audit run, PDF, reflection and trace | Owner independently reproduces a good and failed proof. If the new gate misses, use the previously verified v2 package. |
| Post 1 · Institutions and wallet | Scoped identities, keys, rotating sessions, one-time claims | Three institutions in one holder wallet. Reject claim replay, stolen refresh reuse and cross-tenant reads. |
| Post 2 · Degrees and batches | Canonical claims, degree types, serial allocation, CSV/JSON jobs | Preserve valid rows in a 500-row mixed batch. Measure 1,000 rows. Replays create no duplicate award. |
| Post 3 · Holder sharing | Purpose, fields, expiry, view cap, certificates, QR, manual entry and approved public reason | Scan a generated certificate, race its final allowed view, revoke its link and separately revoke its degree. |
| Post 4 · Two-stage investigation | Minimized telemetry, aggregate-only adapter, durable jobs and bounded fallback | 20 labeled cases, provider outage, malformed output and opt-in synthetic live proof, plus stop in flight. |
| Post 5 · Operations | Rate limits, retention, metrics, redacted logs, PR security checks, load and restore evidence | Record hardware and actual latency/throughput. Owner identifies host and approves publication separately. |

**Campus increment delivered ahead of its scheduled window.** The three-school wallet passed through the local browser. The signed batch endpoint processed a mixed 500-row CSV and a 1,000-row JSON workload. [Results](../traces/campus-wallet.json) · [Cohort run](../traces/campus-cohort.json)

## Rebaseline · 4 December 2026

The owner completed the holder-disclosure integration. Local PostgreSQL and Compose verification remain the evidence for this increment. The owner now reports the production MVP deployed on Render for synthetic/test data; hosted health, recovery and performance evidence are tracked separately below.

| Workstream | Dec 4 status | Evidence / next acceptance |
|---|---|---|
| Student wallet and university model | Implemented: three synthetic institutions, institution-scoped registrars, student-owned claimed enrollments and awards, wallet, claim rotation and batches. | [Campus workflow](../traces/campus-wallet.json); production identity proofing and institution SSO remain open. |
| Holder disclosure and certificates | Implemented and PostgreSQL-tested: purpose/field policies, hash-only share tokens, withdrawal, atomic view cap, certificate QR, serial check, public/private reason separation. | [Disclosure proof](feature-evidence/disclosure-proof.md); cold/concurrent capacity and separately timed expiry remain open. |
| V7 migration and recovery | Applied to backed-up populated local database; restore count/grant/checkpoint drill completed. | [Restore evidence](../traces/audit-restore.json); external checkpoint custody and hosted restore are operational work. |
| Autonomous investigation | Deterministic rules, persisted evidence, operator monitoring and stop/resume are in the local implementation. | Existing synthetic traces/evaluation; 20+ independently labeled cases and third-party model evaluation remain open. No LLM provider is enabled. |
| Product documents | PRD, SRS, matrix, ERD/journey, evaluation and this plan reconciled to observed local acceptance. | Regenerate PDFs from Markdown and visually inspect; owner should independently reproduce key journey before submission. |
| Release operations | Deployed Render production MVP using synthetic/test data; public verifier, authenticated admin app and investigator service are configured through the Blueprint. | Owner reports deployment after the Dec 6 status-128 incident. Current host health could not be independently checked from this workspace. Fresh hosted smoke/restore evidence, cost review, database export, cold/concurrent benchmark, generic API rate limits, source publication/link checks, licensing choice and formal owner acceptance remain open. |

The Render deployment is a production MVP environment for test data, not a claim that the application is ready for real academic records or institutional load. Public source-repository publication remains deferred. Existing performance measurements are bounded local checks and do not establish hosted production capacity.
