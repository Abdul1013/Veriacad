# Feature evidence · local v2

The previous H2-only baseline has been superseded by the v2 release checks. The historical December 1 note remains dated in traces.

| Slice | Observed evidence |
|---|---|
| Issuance, retries and races | PostgreSQL HTTP contract exercised four simultaneous requests, replayed the same file and returned a conflict for a changed request. |
| Revocation | The registrar UI required confirmation. PostgreSQL tests exercised repeated concurrent revocation, conflicting reasons and injected audit failure. |
| Privacy and authenticity | Chrome accepted a Java-issued JWS, rejected a changed file and distinguished revoked status. A reviewer had immediate access to their assigned rationale; another identity was denied. |
| Investigation | A scheduled worker consumed real HTTP receipts and opened a case with evidence IDs. A reviewer recorded a benign disposition. |
| Stop and recovery | The live monitor recorded an active run transitioning to CANCELLED. Receipts continued to queue and explicit resume drained them. A separate drill restarted the worker while stopped. |
| Restore | The independently retained decision checkpoint rejected a stale snapshot and accepted the restored newer snapshot. |

[Local test report](../../traces/acceptance.md) · [Live trace](../../traces/live-investigation.json) · [Recovery report](../../traces/restore-and-grants.json)

File context — evidence for the release requirements and technical defence.

The December 3 auditor increment adds a separate [proof and recovery record](auditor-proof.md). This page preserves the original v2 observations.
