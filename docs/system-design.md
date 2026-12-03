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

**Deployment.** Compose starts PostgreSQL, private administration, the public verifier and the worker. Fresh volumes receive the v2 bootstrap. A one-shot Flyway service baselines that schema and applies the audited migration to both new and populated volumes. Runtime profiles start after migration succeeds. They have separate grants and cannot run Flyway. The public Render/Neon deployment remains deferred by the owner. A future publisher should provision the database using the versioned release scripts, expose only the public profile, use TLS and verify privileges and a restore before routing traffic.

File context — describes implementation and trade-offs for maintainers. [Decision records](decision-log.md) · [Threats](../SAFETY.md)

**Campus architecture.** A global student owns institution-qualified enrollments. Signed award rows reference those enrollments. Key and tenant checks precede wallet disclosure. Each issuance and batch append shares its originating transaction with the ledger. [Data flow and endpoints](campus-operations.md)
