# Software requirements specification · credential verification and revocation

All records use one synthetic issuer. Credential IDs and detector aliases are separate random UUIDs. The public host receives only trusted public keys and the public database login. The private service authenticates issuer, registrar, operator, auditor and two individual reviewers. The scheduled worker has a separate database login and no web listener.

| Requirement | Implemented contract | Check |
|---|---|---|
| ISS-01 · issue | Private POST /api/credentials, issuer bearer, UUID Idempotency-Key, JSON recipientReference and award. 201 new or 200 replay, application/jose attachment. Conflicting content returns 409. | LifecycleContract concurrent issuance |
| SIG-01 · authenticity | Compact JWS, protected alg Ed25519, trusted kid and award+jws or credential-status+jws type. Pin header fields, verify signing input as received. Prior custom files are unsupported. | CredentialSignerTest, Chromium and Node |
| VER-01 · public status | GET /api/trust-keys returns the configured X.509 public key registry. GET /api/credentials/{id}/verification returns only VALID, REVOKED or UNVERIFIABLE after committing the receipt. Invalid reference syntax returns 400; storage outage returns 503. | Browser privacy, live HTTP, signed-state tests |
| REV-01 · revocation | Private POST /api/credentials/{id}/revocations, registrar bearer, required code and rationale (8–320 characters); optional reviewer defaults to reviewer-a. Four enumerated codes: ISSUANCE_ERROR, DUPLICATE_AWARD, ELIGIBILITY_WITHDRAWN, AWARD_REPLACED. The UI requires confirmation. Replays converge; changed decision returns 409. | Atomic audit failure, simultaneous requests and review assignment |
| AUD-01 · lifecycle report | Registrar GET /api/audit, newest 100 lifecycle events. Stores reference, type and time. Private revocation rationale resides in the review item. | SQL bound, HTTP role checks |
| AUD-02 · ordered proof | Private GET /api/auditor/chain/verify returns verified, sequence, hash, firstFailure and reason. Invalid or missing auditor authentication returns 401. Missing coverage start is an integrity failure. | PostgreSQL migration and tamper contract |
| AUD-03 · export | Private GET /api/auditor/events/export accepts json (default) or csv. Both responses carry proof head and verification headers. An unknown format returns 400. The snapshot limit is 50,000 rows (413 on overflow). | Browser downloads and independent Python verification |
| REVW-01 · review | Private GET /api/reviews lists up to 100 assigned references. GET /api/reviews/{id} returns decision, registrar, time, rationale and linked cases, with bounded evidence previews. It audits successful detail reads. Outside assignment returns 404. POST /api/reviews/cases/{id}/disposition accepts BENIGN or FOLLOW_UP, checks assignment, audits the decision. | Two-reviewer denial and disposition tests |
| DET-01 · investigation | One case per credential alias, ten-minute UTC bucket and rule version after five distinct revoked receipt IDs. Unique persisted evidence IDs; operator can reconstruct a run without seeing a name or rationale. | DetectorEvaluationTest, live-workflow trace |
| OPS-01 · control | Operator GET /api/operator/runs lists the last 40 runs, queue and quarantine counts. GET /api/operator/runs/{id} reconstructs the run with its receipts and case IDs. POST /api/operator/stop or /resume returns durable enabled state and generation. New public checks still enqueue while stopped. | Mid-run cancellation, replay and restart drill |

## Reconciled target contracts

New institution-scoped issuance will preserve v2 verification. The new credential format must bind canonical claims to a trusted issuer key and suppress all disclosures on integrity failure. A holder must authorize each scoped share. A withdrawn share returns the same 404 as an invalid, expired or exhausted one. An active scoped share of a revoked degree may show the approved reason code, statement and time. Private notes remain assigned-reviewer data. The [traceability matrix](requirements-matrix.md) defines the remaining stories, performance targets and owner-approved privacy exception.

## Nonfunctional acceptance

- Database transactions bind issuance, revocation and review assignment to their respective audit writes. Use a real PostgreSQL database for race and failure acceptance.
- Responses carry a correlation ID and disable caching. A trust service outage, invalid signature, unsupported file and current status outage have distinct user messages. Suppress stale results after file changes.
- Restrict runtime logins through database grants. Use separate long random tokens, compare hashed tokens and reject duplicate secrets at startup. Use loopback for private administration; external hosting needs TLS and separately managed credentials.
- Limit files to 64 KiB and JSON request bodies to 1 KiB. Queue claims take up to 128 events. Worker failures increment attempts with a three-attempt quarantine. Check the generation and the live run under the shared row lock before changes commit.
- Restore a fresh backup offline and compare it with a separately retained revocation checkpoint before release. Keep owner acceptance and assisted test evidence separately attributable.

File context — specifies contracts for the PRD, controllers, data model, operations and tests. [Implementation design](system-design.md) · [Evidence](evaluation-plan.md)

**Campus contracts.** Student registration, 15-minute access tokens, single-use refresh rotation, tenant-scoped issuance, enrollment claims, paginated wallet and atomic CSV/JSON batch reports are available on the private listener. [Request formats and failure semantics](campus-operations.md)


## Campus and disclosure requirements

| Requirement | Contract | Acceptance |
|---|---|---|
| CAMP-01 · tenant issue | Three synthetic institutions have separate Ed25519 key registries. Issuance uses the highest configured institution key version while trusted public keys retain older versions. Registrar identity and enrollment references are institution-scoped. Idempotency key plus request digest prevents duplicate issuance and rejects changed replay. | `tests/campus_workflow.py`; `CampusWallet` integration contracts; [local rotation trace](../traces/campus-key-rotation.json) |
| CAMP-02 · student claim | Registrar creates/rotates a 24-hour single-use enrollment code. Student account claims it once; wallet shows only awards tied to claimed enrollments. Code delivery is a registrar trust responsibility. | Claim rotation/replay, foreign registrar, separate-holder isolation in campus trace |
| DISC-01 · scoped share | Holder creates share with purpose, visibility flags, expiry and view cap. Raw token is returned only at creation; only its digest is stored. Employment/portfolio cannot expose grade or enrollment reference. Holder may withdraw. | Concurrent final-view acceptance, field allowlist and withdrawn-link uniform 404 |
| DISC-02 · certificate | Authenticated holder can download a one-page PDF with signed award details, serial and QR verification link. | Independent QR decoding from the PDF in `DisclosureAcceptance` |
| VER-02 · public status | Public serial lookup verifies the checksum and status assertion, returning status only. An opaque share token discloses only allowed claims and may carry a school-approved public statement. Altered claims fail closed with 409. | Manual and scoped endpoint HTTP integration checks; stored-claim tamper check |
| REV-02 · revocation explanation | Registrar confirms reason code, bounded public statement and private notes. One transaction stores signed state and assigned decision. Public statement appears only through valid scoped share; private notes are available only to the assigned reviewer. | Privacy split, replay conflict and reviewer assignment acceptance |

**Observed integration status.** V7, certificate QR, concurrent view consumption, disclosure privacy, tamper suppression and warm serial latency passed the local PostgreSQL suite on Dec 4. Details and limits: [campus operations](campus-operations.md) and [disclosure evidence](feature-evidence/disclosure-proof.md).

**Performance targets.** The target of 100 ms p95 and 1,000-row batch under 15 seconds is measurable with a declared fixture and environment; the earlier gap was missing observed benchmark evidence, not an impossible metric. Current local evidence is 6.265459 ms warm serial p95 across 100 sequential requests and 1.708 s for one warm 1,000-row JSON request. No cold-start or concurrent-capacity claim is made.
