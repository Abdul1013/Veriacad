# Auditor proof and independent reproduction

The synthetic school's auditor opens the private **Audit history** page, enters the auditor credential, verifies from the migration boundary and downloads JSON or CSV. A registrar, reviewer or anonymous user cannot access the auditor API with their own credential. No auditor endpoint is registered on the public service.

## Reproduce offline

The verifier uses Python's standard library. With a JSON export downloaded to the working directory, run:

```sh
python3 ops/verify_audit.py audit-events.json --save-checkpoint /private/tmp/first-audit-head.json
python3 ops/verify_audit.py audit-events.csv --checkpoint /private/tmp/first-audit-head.json
```

Use a fresh checkpoint filename. Retain the head under independent custody before verifying a later export. The second export may contain additional events. A content mismatch produces a nonzero exit and the first failing sequence. A shortened history fails when it ends before the checkpoint. Co-located sample files demonstrate the procedure. Custody outside database administration is what gives a checkpoint independent evidentiary value.

## What the proof covers

The first event records counts of earlier v2 lifecycle, case and reviewer records. Each subsequent ledger entry includes sequence, previous hash, institution, actor, action, entity, UTC epoch microseconds and a redacted detail. Each UTF-8 field is prefixed by its decimal byte length and an ASCII colon, then the eight framed fields are hashed with SHA-256. The first previous hash is 64 zeroes. SQL writes, Java verification and Python verification implement this same byte contract independently.

Lifecycle entries identify the credential. A case-open event identifies the case, rule and credential. A changed disposition identifies its case and reviewer. Successful private decision reads and operator state transitions are recorded. An export is one SQL snapshot bounded at 50,000 events. At the bound plus one, the API returns HTTP 413. A corrupted snapshot remains downloadable for investigation and carries a failure indicator.

## Tests and recovery

The PostgreSQL contract upgrades populated v2 data, reruns Flyway, changes one disposable ledger field and forces an append failure during issuance. The role drill restores into a generated temporary database and checks forbidden grants. The browser drill performs real issuance, revocation, verification, autonomous investigation, disposition and stop/resume, then checks the downloaded files and modifies copies offline. The source database stays intact during the tamper drill.

For an upgraded quarantined restore, check both a separately held revocation checkpoint and audit head before reopening:

```sh
python3 ops/recovery.py check retained-decisions.json --database restored_demo --audit-checkpoint retained-head.json
```

If verification fails, record the reported sequence and preserve the export and prior checkpoint. Keep issuance closed on a restored instance until both the revocation checkpoint and audit chain reconcile. A lost tail after the last trusted checkpoint and a fully rewritten database with no independent checkpoint remain residual risks.

[Migration drill](../../tests/migration_restore.py) · [Independent verifier](../../ops/verify_audit.py) · [Browser drill](../../tests/auditor_workflow.py)

[Captured export](../../traces/audit-export.json) · [Reference checkpoint](../../traces/audit-checkpoint.json) · [Observed outcomes](../../traces/auditor-release.md)
