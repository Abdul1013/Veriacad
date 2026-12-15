# Holder disclosure acceptance · 4 December 2026

## Scope

This evidence covers the campus credential path after the three-institution wallet and cohort release: student-controlled shares, certificate QR, public verification, revocation explanation, private reviewer access, and migration/restore behavior. Every record is synthetic. The PostgreSQL suite starts a disposable PostgreSQL 16 database, applies Flyway to a clean schema and exercises real HTTP endpoints using the Spring integration harness.

## Commands and outcomes

| Check | Observed outcome |
|---|---|
| PostgreSQL + H2 contracts | `JAVA_HOME="$(/usr/libexec/java_home)" sh ops/test-postgres.sh -o` — Maven build success, 18 tests, zero failures, errors or skips. Full output retained at `/private/tmp/vericred-disclosure-pg-tests.log` on the local machine. |
| V7 on existing demo data | Backed up the local Compose database, rebuilt and started the services; Flyway V7 migrated the existing populated database. Compose showed PostgreSQL healthy and public, private and worker containers running. The backup is local and not committed. |
| Listener boundary | After migration, public trust-key endpoint returned 200. Public service returned 404 for private auditor route; private listener returned 404 for the public trust-key route. Both listeners are bound to loopback. |
| Printed certificate | One-page PDF rendered. PDFBox rasterized it and ZXing independently decoded the QR from the image. The decoded token completed a scoped graduate-admission verification. |
| View cap race | Four simultaneous requests contended for the final allowed view. One returned 200; the other three returned uniform 404. |
| Disclosure policy | Employment response omitted grade and enrollment reference. Manual serial lookup returned only `{"status":"REVOKED"}` after revocation. A valid scoped share exposed the approved code and school statement, but not private notes. Assigned reviewer could read the internal rationale; a different reviewer received 404. |
| Integrity and lifecycle | Modified request to change a committed revocation conflicted (409). Altered stored signed claims suppressed the result with 409. Withdrawal made the share return 404. |
| Local latency | 100 sequential successful serial checks, warm loopback Spring test server and PostgreSQL test database: p95 6.265459 ms. Single client and no network hop. This supports the local sub-100 ms target, not a hosted or concurrent load claim. |
| Batch throughput | Existing campus trace records a single-client, warm JVM, loopback 1,000-row JSON batch at 1.708 s against PostgreSQL 16 in Docker. No cold-start or concurrent benchmark is represented. |
| Restore and access grants | Quarantined restore retained row counts for nine checked tables. Fifteen forbidden ledger grants were checked. Retained head sequence 48 / `8a53bb6f08e155b8552b3b015d7223eb79475f877a92a9d03bd2da09ec7f744c` verified. Deliberately altered restore failed at sequence 1. See [restore trace](../../traces/audit-restore.json). |

Machine-readable results: [disclosure acceptance](../../traces/disclosure-acceptance.json), [campus workflow](../../traces/campus-wallet.json), [batch run](../../traces/campus-cohort.json), [restore drill](../../traces/audit-restore.json). Test implementation: `DisclosureAcceptance.java` and `CredentialApiIntegrationTest.java`.

## What this establishes and what remains

This establishes behavior in a local synthetic PostgreSQL integration environment and in the local Compose migration/restore drill. It does not establish hosted availability, tenant federation, real student identity, hosted TLS, load capacity, cold performance, an expiry wait-out, general endpoint rate limiting, or institutional production readiness. The 100-request latency loop is sequential and deliberately warm; rerun with documented hardware and cold/concurrent profiles before making capacity claims. The owner reports that the MVP is now deployed on Render for synthetic/test data; deployment health and hosted recovery require separate evidence.

File context — records exact local acceptance scope and limits for [the SRS](../software-requirements.md), [the traceability matrix](../requirements-matrix.md) and the submission README.
