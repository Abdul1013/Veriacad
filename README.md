# Credential Verification & Revocation Platform

FlexiSAF Advanced Backend capstone #5. A school issues a signed award. A graduate shares it with an employer, whose browser verifies the signature locally and checks current status using an opaque ID. A registrar can withdraw the award with a private reason. Repeated checks of a revoked credential create an evidence-backed case for the assigned reviewer.

**Auditor release, 3 December 2026.** A private auditor can verify the ordered SHA-256 ledger and export JSON or CSV. The offline verifier checks exports against a separately retained checkpoint. Coverage starts at the Flyway migration boundary. [Auditor guide](docs/feature-evidence/auditor-proof.md) · [Reconciled requirements](docs/requirements-matrix.md) · [PRD and SRS PDF](docs/release/reconciled-prd-srs.pdf)

**Local deployment.** PostgreSQL, the public verifier, private administration and autonomous worker run as separate Compose services. Publication and license selection are deferred by the owner.

**Campus extension.** Three synthetic registrars can issue institution-signed credentials individually or in CSV/JSON batches. A graduate can claim enrollments from all three in one wallet. [Campus setup and API](docs/campus-operations.md) · [Browser evidence](traces/campus-wallet.json) · [Cohort evidence](traces/campus-cohort.json)

## Start with the demonstration

| Artifact | What it shows |
|---|---|
| [Audited investigation demo · 3 min 41 s](docs/release/audited-credential-demo.webm) | Real issue-to-investigation run, auditor export and independent proof failure on altered copies |
| [Auditor release checks](traces/auditor-release.md) | Commands, scope, evidence and custody limits |
| [Auditor acceptance](traces/auditor-acceptance.json) | Verified export, changed actor and removed tail |
| [Upgrade drill](traces/audit-migration.json) | Record counts preserved across the populated v2 migration and forbidden database grants |
| [Historical v2 captioned video · 3 min 15 s](docs/release/credential-demo.webm) | Real Chrome issuance, tamper rejection, revocation, assigned review, automated investigation, stop and resume |
| [Defence slides · PDF](docs/release/defence-slides.pdf) | Problem, implementation, security decisions, results and limits |
| [Historical v2 acceptance report](traces/acceptance.md) | Runtime, commands and tested code revision |
| [Investigation trace](traces/live-investigation.json) | The exact receipts and case links for an unattended run, plus the cancelled run and resumed checkpoint |
| [Recovery and grants](traces/restore-and-grants.json) | Stale restore rejection, current restore reconciliation, restricted grants and stop persistence |
| [AI-use reflection](docs/ai-use-reflection.md) | Owner decisions, AI implementation, observed checks and personal acceptance still to record |

## Run locally

Requires Docker with Compose, Python 3 and OpenSSL with Ed25519 support. Run these commands from the project root. The generator creates an owner-readable .env and refuses to overwrite an existing file.

```sh
python3 ops/dev_settings.py
docker compose up -d --build
docker compose ps
```

For an **existing v2 installation**, preserve the current secrets and run `python3 ops/dev_settings.py --extend` before `docker compose up -d --build`. This adds the auditor credential. Back up the database first. The one-shot Flyway service upgrades the existing volume before the runtimes start. For a new installation the normal generator creates all credentials.

The first build downloads dependencies. Wait for both Spring HTTP services to respond. Open [the public verifier](http://127.0.0.1:8080/) or [private administration](http://127.0.0.1:8081/). Copy the relevant token from your local .env into the matching password field. Keep that file private. The public service has no private key or administration endpoints.

1. On the private issuer page select a fictional graduate and award. Download the JWS, then choose it on the public page.
2. The opaque credential ID is in the signed payload and registrar audit report. Open the registrar page, select the reason, enter a short factual explanation, assign a reviewer and confirm revocation.
3. Sign into **My reviews** using that reviewer's token. The original explanation is available immediately. The other reviewer cannot access it.
4. Verify the revoked award five times in one fixed ten-minute UTC window. Each public lookup appends a redacted receipt. The worker automatically creates a case, preserving distinct evidence IDs. Open the assigned review again to inspect or disposition it.
5. Use the private operator monitor to watch, stop and resume the worker. New receipts remain queued while stopped. Operator GET /api/operator/runs/{id} returns the recorded input receipts and committed case IDs.

6. Open **Auditor verification and export** on the private listener. Verify the chain, download an export and check it independently. The checked-in synthetic example is directly reproducible.

```sh
python3 ops/verify_audit.py traces/audit-export.json --checkpoint traces/audit-checkpoint.json
```

Use `docker compose stop` to stop the stack while preserving the data. The new v2 volume is separate from older demo data. The v1 custom JSON format is unsupported.

## Synthetic examples and reproducible tests

The [valid award](data/awards/valid-example.jws), [revoked award](data/awards/revoked-example.jws) and [changed award](data/awards/changed-example.jws) belong to the captured demo issuer. Its [public keys](data/awards/example-public-keys.json) are included. A fresh installation creates its own issuer and database. Issue fresh awards there to reproduce live status.

```sh
# Java 21+ and Maven, with JAVA_HOME pointing to the installed JDK
sh ops/test-postgres.sh
node --test tests/browser-verifier.test.mjs

# Running Compose stack; use Python Playwright with installed Chrome
python3 tests/live_workflow.py
python3 tests/restore_and_permissions.py
python3 tests/migration_restore.py
python3 tests/live_workflow.py --auditor --record
```

The database script creates and cleans up a disposable PostgreSQL container. A plain Maven run without the isolated database URL skips the PostgreSQL contract. The live browser test creates synthetic data and refreshes the local fixtures and evidence files. Use its `--record` option with Playwright's video encoder installed to regenerate the captioned video. The recovery drill uses temporary databases and briefly stops the local worker.

## Design and engineering records

[PRD](docs/product-requirements.md) · [SRS and APIs](docs/software-requirements.md) · [System design and algorithms](docs/system-design.md) · [Architecture trade-offs](docs/decision-log.md) · [Safety and threat model](SAFETY.md) · [Risk register](docs/risk-register.md) · [Sprints and milestones](docs/delivery-plan.md) · [Evaluation](docs/evaluation-plan.md) · [Coding rules](AGENT.md) · [Reusable templates](docs/templates/)

The named **AI credential anomaly detector** uses the assignment’s rule-based route. On eight authored synthetic episodes, it flagged two of three episodes labeled for investigation and raised one false alarm. [Episode-level results](traces/detector-evaluation.json)

**Release limits.** Demo bearer identities are suitable for the private local workflow. Public hosting needs an agreed target, TLS, capacity limits, managed credentials and a signed-out link check. An authentic award does not establish the presenter's identity. A revoked-credential alert establishes repeated checks, not intent. The restore comparator covers the decisions present in its independently retained checkpoint. The student’s independent verification, public submission link and license decision remain with the owner.

File context — entry point for the implementation, submission and local evidence.
