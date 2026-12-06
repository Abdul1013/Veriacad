# Credential Verification & Revocation Platform

university issues a signed award. The graduate claims it into a wallet and shares a purpose-scoped verification link or certificate with an employer or admissions office. The recipient checks award authenticity and current status. A registrar controls revocation; the assigned reviewer can read why it happened. Repeated verification events feed a bounded, rules-based investigation for human review. All demo data is synthetic.

## Student journey

1. A registrar issues a signed award for an enrollment at its institution.
2. The school sends the graduate a single-use, expiring claim code through a trusted channel.
3. The graduate registers in the private wallet and claims the award.
4. The graduate creates an employment, graduate-admissions or public-portfolio link, choosing allowed fields, expiry and view limit; they may also download a QR certificate.
5. The employer or admissions reviewer opens the link or scans the QR. The browser checks the issuer signature and the service returns current status. The holder can withdraw a share independently from a school revoking the award.

Registrar code delivery, proof of legal identity, institution federation and an in-product award-request/approval queue are not implemented. The wallet proves possession of a claim code, not identity. See [the full product journey](docs/product-requirements.md) and [schema/ERD](docs/system-design.md#campus-data-model-and-user-journey).

## Current state

The repository contains the legacy issuance/verifier and auditor flow plus the three-institution campus wallet, cohort batches, scoped disclosure, PDF/QR certificates, revocation decisions, assigned reviewer view, autonomous rules worker and operator stop/resume controls. The local PostgreSQL integration run on Dec 4 passed all 18 tests with no skips. The populated Compose database migrated to V7 after a local backup. QR, final-view race, privacy split, modified-claim suppression, restore, ledger grants and local performance evidence are documented below. A portable VPS release package is included; provisioning and public rollout remain deferred.

**Observed local performance:** 100 sequential warm PostgreSQL serial checks had 6.265459 ms p95; one 1,000-row JSON batch took 1.708 s. These are reproducible demo measurements, not hosted or concurrent capacity claims. A full evidence record explains the fixture, command and limits.

## Demo and evidence

| Artifact                                                          | What it shows                                                                            |
| ----------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| [Defence slides (PDF)](docs/release/defence-slides.pdf)            | Product, architecture, privacy, investigation, results and limits                        |
| [Reconciled PRD/SRS (PDF)](docs/release/reconciled-prd-srs.pdf)    | Requirements, contracts, traceability and plan                                           |
| [Disclosure acceptance](docs/feature-evidence/disclosure-proof.md) | PostgreSQL suite, QR decode, view race, reason privacy, restore and benchmark conditions |
| [Campus workflow trace](traces/campus-wallet.json)                 | Three-institution wallet, claim and session boundary results                             |
| [Batch trace](traces/campus-cohort.json)                           | 500-row CSV and 1,000-row JSON synthetic batch measurements                              |
| [Restore trace](traces/audit-restore.json)                         | Populated database row counts, grants and checkpoint result                              |
| [Auditor proof](docs/feature-evidence/auditor-proof.md)            | Chain verification and tamper evidence                                                   |
| [AI-use reflection](docs/ai-use-reflection.md)                     | Assistance, owner decisions and what was independently verified                          |

## Local setup

Requirements: Java 21+, Maven 3.9+, Docker Compose. The existing Compose demo is the quickest path; it reads local configuration and uses synthetic fixtures. Do not publish signing keys, registrar passwords, student records, or local database backups.

```sh
docker compose up -d --build
docker compose ps
```

The public verifier binds to `127.0.0.1:8080`; the private registrar/wallet/reviewer UI binds to `127.0.0.1:8081`. To prepare a new local environment, follow [campus operations](docs/campus-operations.md) and the checked-in `.env.example`. Preserve existing local configuration and back up the database before applying migrations to a populated installation.

## Render deployment

[`render.yaml`](render.yaml) defines the public verifier, managed PostgreSQL, admin web service and investigation worker. The [Render deployment runbook](docs/deployment-runbook.md) explains the free and paid resource split, key setup and security trade-offs. The full system is not free on Render: the admin and worker services are paid, and Free PostgreSQL expires after 30 days. The Blueprint has not been applied to a Render account.

Open `/campus-registrar.html` for campus wallet issuance and `/wallet.html` for student claims/shares. `/issue.html` is a separate legacy v2 demonstration and requires `ISSUER_TOKEN`; those awards do not enter the student wallet. Private roles have separate credentials: campus registrar passwords use `CAMPUS_NORTH_PASSWORD`, `CAMPUS_COAST_PASSWORD` or `CAMPUS_LAKE_PASSWORD`; legacy revocation uses `REGISTRAR_TOKEN`; investigation controls use `OPERATOR_TOKEN`; audit proof and exports use `AUDITOR_TOKEN`; reviewer pages use `REVIEWER_A_TOKEN` or `REVIEWER_B_TOKEN`. Paste only the secret value after `=` from `.env`; never substitute one role's credential for another.

To reproduce the disposable PostgreSQL contracts on a machine with Docker:

```sh
JAVA_HOME="$(/usr/libexec/java_home)" sh ops/test-postgres.sh -o
python3 tests/migration_restore.py
python3 tests/campus_workflow.py
node --test tests/browser-verifier.test.mjs
```

The test script starts a temporary PostgreSQL 16 container. Restore and live workflow scripts operate on the local Compose database and should be run only against the synthetic demo installation. See [evaluation and reproduction](docs/evaluation-plan.md).

## Project and engineering documents

| Document                                                | Purpose                                                      |
| ------------------------------------------------------- | ------------------------------------------------------------ |
| [PRD](docs/product-requirements.md)                      | User roles, journeys, scope and outcome                      |
| [SRS](docs/software-requirements.md)                     | Implemented contracts and acceptance IDs                     |
| [Traceability matrix](docs/requirements-matrix.md)       | Source requirements, implementation, evidence and open gates |
| [System design](docs/system-design.md)                   | Services, ERD, flows, algorithms and trade-offs              |
| [Safety and threat model](SAFETY.md)                     | Trust boundaries and OWASP/NIST control mapping              |
| [Risk register](docs/risk-register.md)                   | Risk, mitigation and residual exposure                       |
| [Delivery plan](docs/delivery-plan.md)                   | Sprint features, milestones and remaining work               |
| [Evaluation plan](docs/evaluation-plan.md)               | Reproduction commands and adverse cases                      |
| [Decision log](docs/decision-log.md)                     | Security and product trade-offs                              |
| [Contributor rules](AGENT.md)                            | File responsibility, code limits, security and testing rules |
| [Reusable project brief](docs/reusable-project-brief.md) | Reusable planning and evidence process for future projects   |
| [Render deployment runbook](docs/deployment-runbook.md)    | Blueprint, plan limits, secrets, deployment and recovery    |

## Remaining release gates

Cold and concurrent capacity tests, generic rate limits, broader detector labels, hosted deployment, publication/license choice and owner-run acceptance are still open. The AI feature is deliberately delivered as a deterministic rules-based baseline; no model API is called. See the [delivery plan](docs/delivery-plan.md) for dependencies and milestones.

File context — entry point for demo users, reviewers and contributors. It depends on the PRD, SRS, system design, Compose configuration and observed traces.
