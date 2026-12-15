# Credential Verification & Revocation Platform

VeriCred is a deployed production MVP for synthetic/test data. It issues, holds, shares and verifies academic credentials, records accountable revocation, and runs a rules-based investigation workflow. The MVP demonstrates authenticity, privacy boundaries, auditability and operational controls. It is not approved for real student records, real academic decisions or production signing keys, and has not been load- or recovery-validated for institutional production use.

## Deployment and submission assets

| Asset | Link |
|---|---|
| Deployed public verifier | [vericred-public.onrender.com](https://vericred-public.onrender.com) |
| Deployed registrar and operations app | [vericred-admin.onrender.com](https://vericred-admin.onrender.com) |
| Audited credential demo video | [Watch on YouTube](https://youtu.be/qFtU_OsQfCY) |
| Defence slides | [Open the Canva presentation](https://canva.link/j3yhxlp7ohbj0i7) · [Download the PDF](docs/release/defence-slides.pdf) |
| Reconciled PRD and SRS | [Open the requirements PDF](docs/release/reconciled-prd-srs.pdf) |
| API guide and runnable request examples | [Endpoint guide](docs/api-guide.md) · [`.http` request file](requests/capstone.http) |
| Database ERD | [ERD and relationship explanation](docs/erd.md) |
| Request/response and database screenshots | [Screenshot index](Screenshots/README.md) — genuine captures remain pending |

**Deployment data classification:** the hosted MVP is for synthetic/test data only. Do not upload learner personal data or private production keys. The Render database plan is temporary; see the [deployment runbook](docs/deployment-runbook.md) for expiry and export limits.

## Repository layout

```text
credential-verification/
├── .github/workflows/       CI verification workflow
├── data/                    Synthetic signed awards and detector fixtures
├── deploy/                  Render entrypoint and database role setup
├── docs/
│   ├── feature-evidence/    Reproducible feature and security evidence
│   ├── release/             Demo videos, presentation, and reconciled PRD/SRS
│   └── templates/           Reusable project and engineering templates
├── ops/                     Local setup, deployment, recovery, and verification tools
├── requests/                Credential-free HTTP request examples
├── Screenshots/             Screenshot index; genuine captures are pending
├── src/
│   ├── main/java/            Spring Boot application and API
│   ├── main/resources/
│   │   ├── db/migration/     Versioned PostgreSQL migrations
│   │   ├── private-ui/       Registrar, wallet, reviewer, operator, and auditor pages
│   │   ├── shared/           Shared browser verification assets
│   │   └── static/           Public verifier assets
│   └── test/java/            Java integration and unit tests
├── tests/                    Browser, API, migration, and workflow checks
├── traces/                   Synthetic run, audit, restore, and acceptance evidence
├── .env.example              Names of required local settings; contains no secrets
├── AGENT.md                  Repository coding and collaboration standards
├── SAFETY.md                 Security boundaries, controls, and residual risks
├── Dockerfile                Local application image
├── Dockerfile.render         Render application image
├── compose.yaml              Local synthetic full-stack environment
├── compose.release.yaml      Hardened production-style Compose overlay
├── pom.xml                   Maven dependencies and build configuration
└── render.yaml               Render Blueprint
```

Generated build output, local environment files, and machine-specific state are intentionally omitted from this overview.

## Product journey

1. A registrar issues an institution-bound, digitally signed award.
2. The registrar transfers a one-time, expiring claim code to the graduate through a trusted channel.
3. The graduate claims the award in a wallet and chooses whether to share a purpose-scoped link or QR certificate.
4. An employer or admissions reviewer verifies the signature and current status. The holder may withdraw a share.
5. A registrar can revoke an award with a recorded reason and an assigned reviewer. Only that reviewer can read the private explanation.
6. Repeated verification events can open an evidence-linked review case. A human reviewer decides what it means; the detector does not revoke credentials or establish misconduct.

All names, institutions, credentials, and events in the demo are synthetic. Claim-code delivery and legal identity proofing are outside the system: claiming a code proves possession of that code, not the holder's legal identity.

## Architecture and key decisions

The Spring Boot application uses one codebase with three runtime profiles and separate PostgreSQL logins. Docker Compose keeps the private app on loopback for local use. The Render deployment uses separate public, admin and worker services; Render's free tier cannot provide the private listener and continuously running worker, so the admin and investigator services use paid plans.

| Decision                                                                              | Why                                                                                                                              | Trade-off or limit                                                                                                                              |
| ------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| Ed25519-signed JWS awards and lifecycle records                                       | A browser can verify authenticity without receiving issuer private keys; explicit key IDs support rotation.                      | Replacing the earlier format requires reissuing old records. Key custody and trust distribution remain operator responsibilities.               |
| Separate `public`, `private` and `worker` profiles and least-privilege DB roles | A public verifier cannot issue or read private review material; the worker receives minimized events and cannot revoke.          | Additional services, configuration and hosted cost. The Render admin web service has a public hostname and relies on application authorization. |
| Status is separate from the signed award                                              | A genuine historical award can later be revoked without changing its original signature.                                         | A file's authenticity alone does not establish current validity.                                                                                |
| Private revocation reason, assigned reviewer                                          | A reviewer gets case context while public checks expose status only; a valid scoped share may show an approved public statement. | Assignment is fixed in this demo. Institutional identity federation and reassignment workflows are not included.                                |
| PostgreSQL-backed deterministic investigation                                         | It avoids an external model/broker dependency and enables durable evidence, stop/resume and reproducible behavior.               | Rules can create false positives and miss cases. A case is only a lead for human review. There is no LLM or provider API integration.           |
| Transactional audit triggers and offline checkpoint verification                      | A state change and its redacted event commit together; an independently held checkpoint can detect changed or truncated history. | PostgreSQL serializes ledger writes. An unanchored ledger suffix can still be rewritten by a database administrator.                            |
| Public verifier plus paid admin/worker on Render                                     | This preserves separate public, private-role and worker processes in the deployed MVP.                                             | It is not a zero-cost full deployment. Render Free PostgreSQL is temporary and has no backups; the deployment is limited to synthetic test data. |

See [architecture decisions](docs/decision-log.md), [system design](docs/system-design.md), [threat model and controls](SAFETY.md), [risk register](docs/risk-register.md), and [Render trade-offs and runbook](docs/deployment-runbook.md).

## Current implementation and release status

The deployed MVP includes the public verifier, campus registrar and student wallet, signed issuance, batch uploads, purpose-scoped shares and QR certificates, revocation, assigned review, audit export/verification, and a rules-based autonomous investigation worker with monitoring and durable stop/resume controls. The recorded integration and restore evidence was produced locally with synthetic data; it is not hosted load or recovery evidence. The API guide and complete ERD are available. Genuine request/response and database screenshots remain pending capture.

**Deployment status (Dec 7, 2026):** the owner reports that the production MVP is deployed on Render; the hosted URLs above are the project endpoints. This workspace could not resolve the Render hosts during this update, so current service health and a hosted end-to-end smoke run could not be independently checked here. The Dec 6 status-128 report is historical, not a statement of current service state. Deployment alone does not establish uptime, capacity, backup recovery, or readiness for real student data.

## Run locally

### Requirements

- Java 21
- Maven 3.9 or later
- Docker with Docker Compose
- Python 3 and OpenSSL for generating local synthetic secrets

### First-time setup

From the repository root, create a private `.env` file. This command refuses to overwrite an existing one:

```sh
python3 ops/dev_settings.py
```

Then build and start the local services:

```sh
docker compose up -d --build
docker compose ps
```

Open the local pages:

| Use                   | URL                                                                                       |
| --------------------- | ----------------------------------------------------------------------------------------- |
| Public verifier       | [http://127.0.0.1:8080/](http://127.0.0.1:8080/)                                           |
| Campus registrar      | [http://127.0.0.1:8081/campus-registrar.html](http://127.0.0.1:8081/campus-registrar.html) |
| Graduate wallet       | [http://127.0.0.1:8081/wallet.html](http://127.0.0.1:8081/wallet.html)                     |
| Legacy v2 issuer demo | [http://127.0.0.1:8081/issue.html](http://127.0.0.1:8081/issue.html)                       |
| Reviewer              | [http://127.0.0.1:8081/reviews.html](http://127.0.0.1:8081/reviews.html)                   |
| Operator monitor      | [http://127.0.0.1:8081/operator.html](http://127.0.0.1:8081/operator.html)                 |
| Auditor               | [http://127.0.0.1:8081/auditor.html](http://127.0.0.1:8081/auditor.html)                   |

Local generated credentials are stored in `.env`; open it on your machine to get the specific campus registrar password or role token you need. Keep each role's credential separate. The campus registrar login is not the legacy issuer token, and reviewer, operator and auditor tokens are distinct. Do not paste `.env` into issues, chat, logs or source control.

For an existing `.env` that lacks the campus setup, run `python3 ops/dev_settings.py --extend` once, then rebuild. Do not regenerate keys for an existing database: installed awards depend on the matching public keys. See [campus operations](docs/campus-operations.md) for claim-code, wallet, batch and sharing workflows.

Useful local operations:

```sh
docker compose logs -f private
docker compose logs -f public
docker compose logs -f worker
docker compose down
```

`docker compose down` keeps the database volume. Do not add `-v` unless you intentionally want to delete the local synthetic database. Back up populated data before applying migrations.

## Verification and evidence

Use the commands that match the evidence you want to reproduce. Some scripts operate on the running Compose database; keep them on the synthetic local environment.

```sh
# Disposable PostgreSQL-backed Java acceptance suite
sh ops/test-postgres.sh -o

# Browser verifier contract
node --test tests/browser-verifier.test.mjs

# Campus wallet, claim and batch workflow (requires Compose services)
python3 tests/campus_workflow.py

# Migration and restore evidence (uses local synthetic databases)
python3 tests/migration_restore.py
```

The recorded local PostgreSQL integration run on Dec 4 passed 18 tests with zero skips. See [evaluation and reproduction](docs/evaluation-plan.md), [disclosure acceptance](docs/feature-evidence/disclosure-proof.md), [auditor proof](docs/feature-evidence/auditor-proof.md), and the [traces directory](traces/acceptance.md). These are local, bounded synthetic results; they are not hosted, concurrent-capacity, or production reliability claims.

## Render deployment

[`render.yaml`](render.yaml) describes the public verifier, managed PostgreSQL, admin web app and investigator worker. Follow the [deployment runbook](docs/deployment-runbook.md) to create deployment signing/session keys, review the plan costs and configure the Blueprint. The full project requires paid Render admin and worker services. The database in this Blueprint is temporary free PostgreSQL, so use synthetic data and export it before expiry.

The Render deployment selects runtime mode through its environment configuration. The admin pre-deploy step initializes a fresh V2 schema before Flyway V3–V7 and applies least-privilege grants. Current uptime and hosted workflow acceptance were not independently verified in this workspace; use the endpoints above for the deployed synthetic-data MVP and see the [runbook](docs/deployment-runbook.md) for operational limits.

## Requirements, engineering standards and project records

The project follows the working agreement in [AGENT.md](AGENT.md): single responsibility per file and function; authored code files under 400 lines; descriptive names; sparse comments for non-obvious behavior; explicit dependency/consumer context; validated trust-boundary input; fail-closed authorization; transaction, idempotency, concurrency and cancellation semantics; synthetic fixtures; and positive, negative, empty-state and permission-boundary evidence.

Security choices are enforced in code and PostgreSQL grants, not prompt text. The safety review maps relevant OWASP API, NIST SSDF and OWASP LLM practices to controls and residual risks. The worker's stop control is durable, actions are auditable, and the signing private key is excluded from the public profile. Read [SAFETY.md](SAFETY.md) before changing an authorization, key, disclosure, lifecycle or autonomy boundary.

| Document                                                                   | Contents                                                                   |
| -------------------------------------------------------------------------- | -------------------------------------------------------------------------- |
| [PRD](docs/product-requirements.md) and [SRS](docs/software-requirements.md) | Users, journeys, system requirements and acceptance conditions             |
| [Requirements traceability](docs/requirements-matrix.md)                    | Requirement to implementation, test and evidence mapping                   |
| [System design](docs/system-design.md)                                      | Services, data model, algorithms and workflows                             |
| [ERD](docs/erd.md)                                                          | Complete relational entities, cardinalities, and relationship explanations |
| [API guide](docs/api-guide.md) and [sample requests](requests/capstone.http) | Endpoint inventory, auth boundaries, and credential-free examples          |
| [Screenshot index](Screenshots/README.md)                                   | Planned evidence captures and redaction requirements                       |
| [Decision log](docs/decision-log.md)                                        | Architecture decisions, rationale, trade-offs and revisit triggers         |
| [Risk register](docs/risk-register.md)                                      | Assumptions, risks, mitigations and residual risk                          |
| [Delivery plan](docs/delivery-plan.md)                                      | Sprints, milestones, deliverables and remaining acceptance gates           |
| [Evaluation plan](docs/evaluation-plan.md)                                  | Reproduction commands, adverse cases and evidence limits                   |
| [AI-use reflection](docs/ai-use-reflection.md)                              | AI assistance, owner choices and independent verification still required   |
| [Reusable project brief](docs/reusable-project-brief.md)                    | Reusable planning and evidence process for future projects                 |
| [Deployment runbook](docs/deployment-runbook.md)                            | Local/Render configuration, keys, recovery and hosting limits              |

## Publication and licensing

The project currently has no license. The owner deferred the licensing decision until public repository publication. Before publishing the source repository, choose and add an OSI-approved license and check that the repository and deployed MVP links open for signed-out reviewers.

<!-- README entry point: depends on the PRD, SRS, system design, Compose/Render configuration and recorded evidence; serves demo users, reviewers and contributors. -->
 