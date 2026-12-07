# Entity relationship diagram

This ERD reflects the PostgreSQL base schema, investigation schema, and Flyway migrations V3–V7. The database stores two award paths: legacy v2 credentials (`credentials`) and institution-bound campus awards (`campus_awards`). They share the verification receipt queue, investigation workflow, and append-only audit ledger but are not joined as the same credential entity.

## Campus accounts, awards, claims, decisions, and shares

```mermaid
erDiagram
  CAMPUS_INSTITUTIONS {
    varchar code PK
    varchar name UK
  }
  CAMPUS_ACCOUNTS {
    uuid id PK
    varchar email UK
    varchar role
    varchar institution FK
  }
  CAMPUS_SESSIONS {
    uuid id PK
    uuid account_id FK
    char current_digest
    timestamptz expires_at
  }
  CAMPUS_REFRESH_TOKENS {
    char digest PK
    uuid session_id FK
  }
  CAMPUS_ENROLLMENTS {
    uuid id PK
    varchar institution FK
    varchar enrollment_ref
    uuid holder_id FK
    char digest UK
    timestamptz expires_at
  }
  CAMPUS_AWARDS {
    uuid id PK
    varchar institution FK
    uuid registrar FK
    uuid request_key
    varchar enrollment_ref FK
    text signature
    text key_id
  }
  CAMPUS_STATES {
    uuid award_id PK
    uuid alias UK
    text status
    text signature
  }
  CAMPUS_DECISIONS {
    uuid award_id PK
    uuid registrar FK
    text reviewer
    text internal_notes
  }
  CAMPUS_SHARES {
    uuid id PK
    uuid award_id FK
    uuid holder FK
    char digest UK
    text purpose
    timestamptz expires_at
  }
  CAMPUS_UPLOAD_BATCHES {
    uuid id PK
    varchar institution FK
    uuid registrar FK
    uuid request_key
    jsonb result
  }
  CAMPUS_REVIEW_READS {
    uuid award_id FK
    text reviewer
    timestamptz occurred_at
  }
  CAMPUS_STATE_BACKFILL {
    uuid award_id PK
  }

  CAMPUS_INSTITUTIONS ||--o{ CAMPUS_ACCOUNTS : scopes
  CAMPUS_INSTITUTIONS ||--o{ CAMPUS_ENROLLMENTS : owns
  CAMPUS_ACCOUNTS o|--o{ CAMPUS_ENROLLMENTS : claims
  CAMPUS_INSTITUTIONS ||--o{ CAMPUS_AWARDS : issues
  CAMPUS_ACCOUNTS ||--o{ CAMPUS_AWARDS : registrar
  CAMPUS_ENROLLMENTS ||--o{ CAMPUS_AWARDS : contains
  CAMPUS_ACCOUNTS ||--o{ CAMPUS_SESSIONS : authenticates
  CAMPUS_SESSIONS ||--o{ CAMPUS_REFRESH_TOKENS : rotates
  CAMPUS_AWARDS ||--|| CAMPUS_STATES : current_status
  CAMPUS_STATES ||--o| CAMPUS_DECISIONS : revocation_decision
  CAMPUS_ACCOUNTS ||--o{ CAMPUS_SHARES : holder
  CAMPUS_AWARDS ||--o{ CAMPUS_SHARES : disclosed_by
  CAMPUS_INSTITUTIONS ||--o{ CAMPUS_UPLOAD_BATCHES : tenant
  CAMPUS_ACCOUNTS ||--o{ CAMPUS_UPLOAD_BATCHES : registrar
  CAMPUS_DECISIONS ||--o{ CAMPUS_REVIEW_READS : read_audit
  CAMPUS_AWARDS ||--o| CAMPUS_STATE_BACKFILL : migration_queue
```

`campus_institutions` is the tenant root. Registrar accounts carry exactly one institution; student accounts have none. Institution-scoped enrollments may be unclaimed or claimed by one student. An enrollment is uniquely identified by `(institution, enrollment_ref)` and may have multiple awards. Each campus award references its issuer institution, registrar account, and composite enrollment key. Its idempotency key is unique together with institution as `(institution, request_key)`.

Each campus award has exactly one current signed state. It may have zero or one revocation decision; the decision holds the private rationale and assigned reviewer. A holder may create multiple purpose-limited shares for an award; only a digest of each raw share token is persisted. Sessions belong to accounts, and refresh-token rows belong to a session. Upload batches are tenant/registrar scoped and store a bounded result document; individual row outcomes are not normalized into a separate table in this release. `campus_state_backfill` is a migration work queue for verified historic awards.

## Legacy credentials and lifecycle review

```mermaid
erDiagram
  DEMO_RECIPIENTS {
    varchar recipient_reference PK
    varchar recipient_name
  }
  CREDENTIALS {
    uuid id PK
    uuid request_key UK
    uuid alias UK
    varchar recipient_reference
    varchar lifecycle_status
    varchar key_id
  }
  CREDENTIAL_AUDIT_EVENTS {
    bigint event_id PK
    uuid credential_id FK
    varchar event_type
  }
  REVIEW_ITEMS {
    uuid credential_id PK
    uuid alias UK
    varchar assigned_to
    varchar registrar
    varchar reason_code
    varchar rationale
  }
  REVIEW_ACCESS {
    bigint access_id PK
    uuid credential_id FK
    varchar reviewer
    varchar action
  }
  PUBLIC_STATUS {
    uuid id PK
    uuid alias
    varchar lifecycle_status
    varchar lifecycle_key_id
  }

  CREDENTIALS ||--o{ CREDENTIAL_AUDIT_EVENTS : lifecycle
  CREDENTIALS ||--o| REVIEW_ITEMS : review_reason
  REVIEW_ITEMS ||--o{ REVIEW_ACCESS : access_log
  CREDENTIALS ||--|| PUBLIC_STATUS : public_projection
```

`credentials` stores a signed legacy award and current lifecycle assertion. It may have lifecycle events and at most one review record. Reviewer reads attach to that review record. `public_status` is a restricted SQL view over `credentials`, not a separate stored table. `demo_recipients` is a synthetic issuance catalog; there is intentionally no database foreign key from historical credential rows to it because issuance stores a recipient snapshot.

## Shared investigation and audit records

```mermaid
erDiagram
  VERIFICATION_EVENTS {
    uuid event_id PK
    uuid alias
    varchar outcome
    boolean processed
    integer attempts
  }
  INVESTIGATION_CASES {
    uuid id PK
    uuid alias
    timestamptz window_start
    varchar rule_version
    varchar disposition
  }
  CASE_EVIDENCE {
    uuid case_id PK
    uuid event_id PK
  }
  WORKER_RUNS {
    uuid id PK
    bigint generation
    varchar stage
    varchar reason
  }
  RUN_RECEIPTS {
    uuid run_id PK
    uuid event_id PK
  }
  RUN_CASES {
    uuid run_id PK
    uuid case_id PK
  }
  WORKER_CONTROL {
    integer id PK
    boolean enabled
    bigint generation
  }
  WORKER_FENCE {
    integer id PK
    integer lock_marker
  }
  AUDIT_EVENTS {
    bigint sequence_no PK
    text previous_hash
    text event_hash
    text entity
  }

  INVESTIGATION_CASES ||--o{ CASE_EVIDENCE : cites
  VERIFICATION_EVENTS ||--o{ CASE_EVIDENCE : supports
  WORKER_RUNS ||--o{ RUN_RECEIPTS : processes
  VERIFICATION_EVENTS ||--o{ RUN_RECEIPTS : receipt
  WORKER_RUNS ||--o{ RUN_CASES : opens
  INVESTIGATION_CASES ||--o{ RUN_CASES : case
```

`case_evidence`, `run_receipts`, and `run_cases` are join tables that preserve event/case/run provenance. `worker_control` and `worker_fence` are singleton coordination rows. Both legacy and campus verification writes use `verification_events`; their aliases are intentionally not declared as foreign keys because they belong to two separate award domains. The worker and audit tables therefore refer to opaque aliases or polymorphic entity IDs where a relational FK would either expose data across trust boundaries or fail to model both domains.

`audit_events` is a hash-chained append-only ledger. Its `entity` field is polymorphic and intentionally has no FK to a single domain table. PostgreSQL triggers append lifecycle, review, investigator, operator, and campus events in the same transaction as the originating write. An independently retained checkpoint is needed to detect a missing tail after restore.

## Relationship summary

| Relationship | Cardinality and enforcement |
|---|---|
| Institution → registrar accounts/enrollments/awards | One institution can have many rows; registrar and enrollment references are tenant-scoped. |
| Student → enrollments → awards | A student can claim many enrollments; each enrollment may contain multiple awards; wallet queries are scoped by holder ID. |
| Campus award → state → decision | One signed award has one signed state and at most one private revocation decision. |
| Campus award/student → shares | Each share has one award and one holder; both may have many shares. Only token digests are stored. |
| Credential → lifecycle/review | Legacy credentials can have many lifecycle events and one review record; a review can have many access events. |
| Receipt/case/run → evidence joins | Composite primary keys prevent duplicate evidence and duplicate run membership. |
| Domain write → audit ledger | Trigger-based logical association; ledger entity references are polymorphic rather than relational FKs. |

This is a logical ERD of the actual tables/views and declared relational constraints. Check types, constraints, privileges, and trigger behavior in [schema.sql](../src/main/resources/schema.sql), [investigation.sql](../src/main/resources/investigation.sql), [run-evidence.sql](../src/main/resources/run-evidence.sql), and [Flyway migrations](../src/main/resources/db/migration/).

File context — documents persistence relationships from the SQL schema and migrations; serves reviewers, operators, and engineers.
