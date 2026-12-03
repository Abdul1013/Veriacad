# Product requirements · Credential Verification & Revocation

**Product owner:** internship candidate. **Release:** December 3 auditor increment, synthetic, Advanced Backend. **Outcome:** an employer can verify what a school awarded, and an assigned reviewer can explain a revocation and investigate later activity.

| Actor | Job | Observable success |
|---|---|---|
| Issuer | Issue a roster-backed award with the correct recipient and award | A retry downloads the identical signed file and leaves one issuance event |
| Auditor | Establish whether the recorded lifecycle and investigation history is consistent | Verify an ordered export and detect a changed actor or removed tail against a previously retained checkpoint |
| Graduate | Share an award with an employer | A portable .jws file works without a graduate account or public directory |
| Employer | Verify the school, award and recipient; check live status | Changed claims fail; an authentic revoked award displays both outcomes; only an opaque ID leaves the browser |
| Registrar | Withdraw an award with an accountable reason | Confirmation, reason code, factual rationale and assignment produce one atomic decision |
| Reviewer | Understand why a credential was revoked and whether repeated checks warrant follow-up | Assigned decision visible immediately, supporting event IDs after the threshold, disposition recorded; another reviewer receives no decision details |
| Operator | Observe and contain a delegated investigation | See stage, counts and generation; one stop fences in-flight work; resume drains the queue |

The release uses a single synthetic school, individual demo-role tokens, PostgreSQL and a deterministic anomaly detector. A signed name allows comparison with the applicant. Proving the presenter's identity, automated disciplinary decisions, real learner data and provider-generated summaries are outside this release.

**Product direction.** The source PRD describes a portable wallet spanning three universities, scoped disclosure for employers and admissions, and a two-stage investigation. School-approved public statements are a separate field from the assigned reviewer’s private rationale. Serial-only checks expose status. A holder can withdraw a share independently of a registrar revoking an award. These are post-submission features. [Source-by-source acceptance matrix](requirements-matrix.md)

**Success measures.** Record end-to-end browser results, database concurrency and rollback results, a stopped and resumed run, false alerts and misses on labeled episodes, and the operator's recovery procedure. A case is evidence to review. Repeated checks can come from one benign visitor. See [evaluation](evaluation-plan.md) and [delivery](delivery-plan.md).

File context — translates the internship brief and owner choices into requirements used by the SRS and acceptance tests.

**Campus milestone.** A graduate can claim educational awards from three schools into one wallet. A registrar can issue a mixed cohort and inspect redacted row errors. [Campus workflow](campus-operations.md)
