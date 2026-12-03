# Requirements reconciliation · 3 December 2026

Source edition: *VeriCred Academic Platform — SRS & PRD*, ten pages, SHA-256 `d1ac0f0bd651db271c48f17d4ec36ecb3c3a7da8d4a8392e63f2b8112414d03f`. The source describes a multi-university product. The recorded December auditor demo uses one synthetic school. The subsequent campus release supports three independently keyed synthetic institutions. The owner selected auditor integrity proof for the December 7 demo and authorized link-only disclosure of a school-approved public reason in the later holder workflow.

| PDF requirement and story | What a user can do in the local release | Gap or acceptance gate |
|---|---|---|
| FR-1, US-01 · pp. 2–3 | Issue a roster-backed award individually, download its Ed25519 JWS, replay a request without duplicate issuance. | Campus issuance signs five degree levels with institution-bound keys. A 500-row CSV produced 498 awards and two row errors; a 1,000-row JSON batch completed in 1.708 s on one warm local run. |
| Holder, US-02 · pp. 2–3 | A graduate claimed bachelor’s, master’s and doctoral awards from three institutions in the Chrome wallet. | Code rotation and reuse, foreign registrars, a separate holder and stolen-refresh reuse were tested. |
| FR-2, US-03 · pp. 2–3, 10 | The current award is a signed file. | Sprint 3 adds a graduate certificate with institution, level, field, award date, fingerprint, serial and a scannable QR authorized by the holder. |
| FR-3, US-04 · p. 3 | Public status requests send an opaque credential identifier. | Sprint 3 adds employment, admissions and portfolio purposes, field allowlists, hash-only storage of 256-bit share tokens, expiration, withdrawal and atomic final-view consumption. |
| FR-4, US-05 · pp. 3, 6 | Browser verifies the award. Public server verifies signed lifecycle state. Registrar records the explanation. Assigned reviewer can inspect it. | Sprint 3 adds serial plus checksum and verifies reconstructed new-format claims on each read. Valid scoped shares may disclose approved code, date and statement. Manual serial lookups show status only. |
| FR-5, US-06 · pp. 3–4, 10 | Real HTTP receipts feed a scheduled rules worker. Reviewer sees evidence. Operator can stop, inspect and resume. | Sprint 4 adds velocity, geographic dispersion, enumeration and borderline model triage. Test 20 checks from four countries, retain human authority, evaluate 20 labeled cases and require opt-in live synthetic proof. |
| FR-6, US-07 · pp. 3–4, 8–9 | Private auditor verifies the ordered SHA-256 history and downloads CSV/JSON. Independent verifier detects rewrites and a missing tail against a retained checkpoint. | Coverage begins at migration. Campus issuance, claims and completed batches now join the ledger in their original transactions. Independent external checkpoint custody is an operations milestone. |

## Nonfunctional and operational acceptance

| PDF target | Evidence or outstanding work |
|---|---|
| Verification p95 below 100 ms excluding network; 1,000 credentials in under 15 seconds | The local 1,000-row JSON test passed in 1.708 s. A timed 1,000-row CSV test and public signed-read p95 remain open. Report hardware, fixture, concurrency, failures and both cold and warm conditions. |
| Every issued credential signed; changed stored claims suppressed | Compact JWS and signed status supported. New-format RFC 8785 canonicalization, per-institution key binding and on-read integrity failure for all claims belong to sprints 2–3. Keep old awards verifiable. |
| Raw share tokens absent; IP pseudonym rotated daily; model receives zero PII | Existing receipts omit network identifiers. Future trusted ingress may derive country and daily keyed pseudonym then discard raw IP. Send only aggregate counts to the provider. Test logs, traces, DTO and provider mock with synthetic canaries. |
| AI outage preserves public verification and rule alerts | Current detector is deterministic. Sprint 4 requires strict output schema, bounded time and cost, confidence below 0.70 fallback, and rejection of late results after the kill switch. |
| Runtime ledger grants restricted; proofs identify tampering | Definer-owned triggers append under one transaction lock. Runtime identities have no direct ledger insert, update, delete or truncate. Private auditor API reads through the private service. |
| Short-lived JWTs, rotating refresh, Argon2id, tenant and method guards | Campus uses 15-minute signed access JWTs, Argon2id, rotating refresh families, and role and tenant checks. Legacy v2 roles retain their local demo tokens. |
| Limits and non-enumeration | Current request/queue bounds implemented. Sprint 3 adds share limits, uniform 404 for unavailable shares and Bucket4j rate limits. The checksum detects transcription errors and conveys no authority. |
| Migrations, telemetry, CI, deployment | Versioned Flyway upgrade and local Compose roles in auditor release. Sprint 5 covers Actuator, redacted structured logs, dependency scanning, Testcontainers CI, load tests and managed-host acceptance. |
| Key custody, anchoring and adverse environments | Production KMS/HSM, independently retained daily audit heads and recovery procedures require separate custodians. Include benign VPNs in detector evaluation. |

A holder-withdrawn, exhausted, expired or invalid share returns uniform 404. A valid share for a school-revoked credential returns the approved explanation. Existing reviewer notes must never become public by default. Clinical, legal or disciplinary conclusions cannot be inferred from repeated verification.

[Contracts and checks](software-requirements.md) · [Implementation milestones](delivery-plan.md) · [Audit reproduction](feature-evidence/auditor-proof.md)
