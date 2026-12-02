# Observed run — H2 credential API tests

- **Run date:** 2026-12-01
- **Command:** `JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home PATH=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home/bin:$PATH mvn -q test`
- **Runtime:** Temurin Java 25.0.4.1; Maven; Spring Boot 3.4.3; H2 PostgreSQL compatibility mode
- **Observed:** Maven exit code 0. Credential signer unit test passed. Credential anomaly rule tests passed. HTTP test exercised issuance, idempotency, role denial, status, audit rollback and repeated revocation against H2.
- **Browser check:** `node --test tests/browser-verifier.test.mjs` passed: authentic claims rendered only after signature validation; a changed name was rejected; status request included only the opaque credential ID.
- **Not observed:** PostgreSQL test was skipped because Testcontainers could not connect to a valid Docker daemon. No PostgreSQL concurrency or recovery claim is made.
- **Privacy:** tests use fictional roster data and ephemeral test keys/tokens. No real learner data or runtime secret is recorded.
- **Revision:** no Git repository metadata was available in this workspace.

**File context** — Captures one actual H2 test run. Depends on Maven test reports and serves reproducibility/review.
