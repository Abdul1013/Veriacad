# System design · auditor release

```mermaid
flowchart LR
  Issuer --> Private[Private Spring service]
  Private -->|signed JWS download| Holder
  Holder --> Browser
  Browser -->|opaque ID only| Public[Public status service]
  Public -->|signed state projection| DB[(PostgreSQL)]
  Public -->|redacted receipt| DB
  Registrar -->|reason and assignee| Private
  Private --> DB
  DB -->|unprocessed receipts| Worker[Scheduled worker]
  Worker -->|case evidence and checkpoint| DB
  Reviewer -->|assigned decision and disposition| Private
  Auditor -->|verify and export| Private
  Private -->|ordered snapshot| Ledger[(Audit events)]
  Operator -->|monitor stop resume| Private
```

**Trust and contracts.** The public application verifies signed lifecycle assertions using its key registry. The browser verifies compact JWS award files independently of the status decision. Only the private runtime loads the signing key. Status and signing are distinct types with exact protected headers. A trust key is selected exclusively from configuration. A changed database state must match its signed assertion. A rollback to an older genuine assertion requires independent restore reconciliation.

**Storage.** Unique issuance request keys resolve retried and concurrent requests. A row lock, unique lifecycle event constraint and transaction protect revocation. Assignment and rationale are private. Review access and dispositions use a second audit table. A restricted view excludes award and recipient details from the public database role. The status writer appends an opaque alias, server event UUID and outcome, with database-generated time.

**Investigation.** A scheduler claims at most 128 pending event rows and persists an EVALUATING run. On the following turn it groups revoked evidence in a hash map of (alias, UTC bucket) to sets of distinct event IDs. At most five prior processed events per touched bucket are needed to establish the threshold across batch boundaries. The indexed historical lookup and unique case/evidence keys avoid a full-history scan. Input memory is proportional to bounded batch size and touched buckets. Evidence insertion is idempotent. Case changes, processed flags and terminal run result commit together.

**Concurrency.** The worker serializes claim and commit against one dedicated lock row. The operator takes that same lock to stop, increments the generation and records cancellation. Active runs check generation and live status before committing. A crashed claim expires after one minute. Failed batches retry on subsequent scheduled turns and quarantine after three attempts. This design supports one active run at a time and can delay unrelated events if a batch fails.

**Audit transaction and algorithm.** Database triggers bind lifecycle, case, review and control events to the same transaction as their originating write. An advisory transaction lock serializes the head lookup and primary-key insert. The sequence is the previous committed position plus one. A rollback releases the lock without creating a gap. Java checks an ordered snapshot in one pass with linear time and bounded memory. The Python reader can stream CSV and compare an older trusted prefix head. SQL, Java and Python use byte-length framing for unambiguous SHA-256 inputs. A checkpoint comparison extends detection to a missing tail.

**Deployment.** Compose remains the local reproducibility path: PostgreSQL, private administration, public verifier, migration runner and worker use separate runtime grants. The owner reports the Render production MVP is deployed for synthetic/test data. The last recorded startup issue was status 128 on Dec 6; current service health was not independently checked during the Dec 7 documentation update because the workspace could not resolve the Render hosts. Render Free does not support private services or background workers, so admin is a paid public web service protected by application authentication and worker uses a paid plan. That deployment has no network-private admin boundary. Its Free Postgres plan expires after 30 days and lacks backups. The Render wrapper bootstraps the V2 baseline on an empty database, applies Flyway, grants runtime roles, builds a JDBC URL, and removes the database-owner URL before launching Java. Deployment does not establish production capacity, recovery or suitability for real learner data. See the [deployment runbook](deployment-runbook.md) for operating steps and evidence limits.

File context — describes implementation and trade-offs for maintainers. [Decision records](decision-log.md) · [Threats](../SAFETY.md)

**Campus architecture.** A global student owns institution-qualified enrollments. Signed award rows reference those enrollments. Key and tenant checks precede wallet disclosure. Each issuance and batch append shares its originating transaction with the ledger. [Data flow and endpoints](campus-operations.md)

**Relational model.** The focused campus ERD below shows the wallet journey. The [complete ERD](erd.md) adds legacy credential records, lifecycle reviews, worker provenance, database ledger relationships, and relationship explanations across the full schema.

## Campus data model and user journey

```mermaid
erDiagram
  CAMPUS_INSTITUTIONS ||--o{ CAMPUS_ACCOUNTS : scopes
  CAMPUS_INSTITUTIONS ||--o{ CAMPUS_ENROLLMENTS : owns
  CAMPUS_ACCOUNTS ||--o{ CAMPUS_ENROLLMENTS : claims
  CAMPUS_INSTITUTIONS ||--o{ CAMPUS_AWARDS : issues
  CAMPUS_ACCOUNTS ||--o{ CAMPUS_AWARDS : registrar
  CAMPUS_ENROLLMENTS ||--o{ CAMPUS_AWARDS : identifies
  CAMPUS_AWARDS ||--|| CAMPUS_STATES : current_status
  CAMPUS_STATES ||--o| CAMPUS_DECISIONS : private_reason
  CAMPUS_ACCOUNTS ||--o{ CAMPUS_SHARES : holder
  CAMPUS_AWARDS ||--o{ CAMPUS_SHARES : disclosed_by
  CAMPUS_UPLOAD_BATCHES }o--|| CAMPUS_INSTITUTIONS : tenant
```

`campus_institutions` anchors each tenant. `campus_accounts` holds students and registrars; a registrar must have one institution, while a student has none. `campus_enrollments` belongs to an institution and becomes associated with one student only after a valid claim code is redeemed. `campus_awards` stores issuer, registrar, claims, signed JWS, key ID and idempotency digest and has a composite institution/enrollment foreign key. `campus_states` stores the separately signed current state and a public lookup alias. `campus_decisions` stores registrar identity, assigned reviewer and private notes. `campus_shares` stores only a digest of the bearer token, holder, award, purpose, visible-field flags, expiry, view cap and withdrawal state. `campus_upload_batches` tracks the tenant-scoped batch and row outcome report. Audit records are append-only in the existing shared ledger and reference an entity; public verification receipts store alias and outcome only.

**Journey:** (1) registrar authenticates in its tenant and issues an award to a valid institution enrollment; (2) registrar sends or rotates the 24-hour claim code through a separate trusted channel; (3) graduate registers and redeems it in the private wallet; (4) wallet lists only claimed awards and lets the holder issue a scoped employment, graduate-admission or portfolio share or a PDF certificate; (5) recipient opens the link or scans the QR, the browser checks issuer signature and then current status; (6) holder may withdraw the link, while only the registrar may revoke the award; (7) a valid scoped share can show a bounded approved public explanation, but manual serial lookup is status-only and private notes remain assigned-reviewer only.

The data model currently allows one student account to claim multiple institution enrollments, and each enrollment to own multiple awards. It does not provide an employer login, proof of the student's legal identity, an in-product registrar request/approval queue, or a credential-transmission email service. A graduate who needs an award claims the code supplied by the school and creates a share. Registrar delivery, identity checks and any request workflow are future institutional integrations, not implied capabilities.

**Key rotation.** New awards use the highest configured numeric key version for the issuer. Old public keys remain in the trusted verification registry, but retired private keys are removed. The Dec 5 local recovery advanced COAST and LAKE to v2 after their v1 private keys were exposed in a diagnostic shell error; existing awards continue to verify with retained v1 public keys. [Redacted rotation record](../traces/campus-key-rotation.json)
