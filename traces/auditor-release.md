# Local auditor release · 3 December 2026

This release was tested in the working tree based on `1c9a82a`. The original v2 evidence remains dated separately. Data, role identities and investigations are synthetic.

| Executed check | Observed result |
|---|---|
| `sh ops/test-postgres.sh -o` | 15 Java tests, zero failures, errors or skips. Six PostgreSQL HTTP tests include a populated Flyway upgrade, idempotent migration, concurrent lifecycle writes, rollback, role checks and altered-record detection. |
| `node --test tests/browser-verifier.test.mjs` | Three independent verifier tests passed. |
| `python3 tests/fresh_audit_install.py` | Fresh Compose volume bootstrapped v2 and migrated to a single coverage-start event with zero prior actions. The disposable project was removed. |
| `python3 tests/migration_restore.py` | A populated v2 copy retained all nine checked table counts. Fifteen forbidden ledger privileges were denied. A later restore matched sequence 36. Changing its first actor triggered a mismatch at sequence 1. |
| `python3 tests/live_workflow.py --auditor --record` | Chrome completed issuance, tamper rejection, assigned review, autonomous case creation, disposition, stop/resume and auditor export. JSON and CSV verified independently. Altering a copied actor broke sequence 2. Removing the tail failed at sequence 36. The 3:41 recording is 1184 × 848. |
| `python3 tests/test_offline_audit.py` | Four tests passed for ambiguous JSON/CSV fields, empty input, malformed checkpoint, prefix extension, unrelated head, changed actor, omitted event and unexpected column. |
| Separate listener checks | Private anonymous and registrar access returned 401. Invalid format returned 400. Both public auditor routes returned 404. Authorized private verification returned 200. |
| Requirements and defence | Editable sources regenerated two seven-page PDFs. Both were rendered and inspected. Every repository-local Markdown link was checked. |

The first fresh-install harness attempt used an unsupported Compose run flag. The corrected command selected the locally built migrator image and the isolated rerun passed. The source v2 database was backed up locally before applying the rehearsed migration. Existing private role credentials and signing keys were preserved.

The checkpoint in the repository is a reproducible sample. It shares custody with the export. A separately controlled checkpoint is required for a production claim about truncation. The owner has yet to record an independent verification. The wider multi-institution specification has its own [acceptance matrix](../docs/requirements-matrix.md).

[Auditor results](auditor-acceptance.json) · [Audited investigation](audited-investigation.json) · [Fresh install](audit-fresh-install.json) · [Upgrade](audit-migration.json) · [Restore](audit-restore.json)

Source fingerprint for this local run (sorted source paths plus binary SHA-256 digests): 4e9a0ad3bb31ec8481a87fa25d341841b4a38c5f48bc261822e87af76ba1832b
