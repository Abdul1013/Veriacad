# Product requirements · Credential Verification & Revocation

**Product owner:** internship candidate. **Release:** December 7, 2026 production MVP deployment for synthetic/test data, Advanced Backend. **Outcome:** a school issues a signed award; its graduate claims it into a wallet and shares an authorized verification link or certificate; an employer or admissions reviewer checks authenticity and current status. The school controls award status, and its assigned reviewer can inspect the private revocation explanation.

## Users and journey

| Actor | Job | Observable success |
|---|---|---|
| University registrar | Issue an award to an institution-scoped enrollment; rotate a claim code; revoke an award with an accountable reason | Signed award is retrievable, retries are idempotent, and lifecycle decision and audit event commit together |
| Student / graduate | Register a wallet, claim a school-provided one-time enrollment code, view awards from multiple institutions, create and withdraw purpose-scoped shares, download a certificate | Only claimed awards appear in the holder's wallet; link creation discloses only selected, permitted fields and can be withdrawn |
| Employer or admissions reviewer | Open the graduate's share link or scan the certificate QR | Browser sees a bounded verification response and can confirm the signed claims and current status; a valid share may include only authorized fields |
| Registrar-appointed reviewer | Understand why an award was revoked and assess associated investigation evidence | Assignment-only access exposes the private rationale and evidence; access and disposition are audited |
| Operator | Observe and contain autonomous detection work | Live run state is visible; durable stop fences in-flight work; explicit resume drains queued receipts |
| Auditor | Establish whether recorded lifecycle and investigation history is consistent | An ordered export verifies or reports the first mismatch against an independently retained checkpoint |

**Primary journey:** registrar issues an institution-bound signed award → registrar sends a short-lived claim code to the graduate through a trusted channel → graduate claims the enrollment in the private wallet → graduate chooses Employment, Graduate Admissions or Public Portfolio, selects permitted fields and creates a link or PDF certificate → the recipient follows the link or scans the QR → browser checks the issuer signature and retrieves current status using an opaque reference → school revocation changes live status without changing the historical signed award. The graduate can withdraw a share independently. A school-approved public revocation statement may appear only on a valid scoped share; manual serial checks reveal status only. Internal notes remain private to the assigned reviewer.

The MVP is deployed for synthetic/test data. The school-to-student claim-code delivery and identity proofing are trust dependencies outside the system. A claimed wallet demonstrates possession of the code, not verified legal identity. Every deployed record and fixture must remain synthetic; do not use real learner data.

## Scope and limits

The deployed MVP supports three separately keyed fictional institutions, registrar and student accounts, holder-owned enrollments, signed awards, batches, wallet claims, scoped sharing, QR certificates, public checks, revocation decisions and a deterministic rules-based investigation path. It does not prove the holder's identity, make a disciplinary finding, revoke automatically, or use a generative model. Provider-backed AI, production identity federation, production KMS/HSM, institutional-scale operations and real student data are outside this MVP.

| User | Job | Outcome |
|---|---|---|
| Registrar | Issue a roster-backed award | A retry downloads the identical signed file and leaves one issuance event |
| Student / graduate | Claim and share awards | Own wallet includes only claimed awards; share can be scoped and withdrawn |
| Employer | Verify award and current status | Changed claims fail; signature and status remain distinct; only necessary fields are disclosed |
| Reviewer | Understand a revocation and later checks | Assigned decision and evidence are available; other reviewers receive no decision details |
| Operator | Observe and control autonomous work | Current stage, counts and generation are visible; stop persists and resume is explicit |
| Auditor | Verify recorded history | Offline proof detects a changed event or missing tail relative to retained checkpoint |

**Success measures:** record user journey acceptance, API and database race behavior, privacy boundaries, outage/recovery semantics, performance fixture and environment, false alerts and misses, and operator restore procedure. A case is a review lead. Repeated checks can be benign. See [evaluation](evaluation-plan.md), [traceability matrix](requirements-matrix.md) and [delivery plan](delivery-plan.md).

File context — translates capstone requirements and owner choices into observable behavior for the SRS, schema, UI, tests and release evidence.
