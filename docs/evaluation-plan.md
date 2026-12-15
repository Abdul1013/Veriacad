# Evaluation and reproduction

| Question | Check and observable outcome |
|---|---|
| Does the data remain consistent? | Run sh ops/test-postgres.sh. The shared HTTP contract creates concurrent issuance and revocation requests. Inspect replay identity, audit-event counts, atomic rollback if the audit write fails, reassignment denial and evidence de-duplication. |
| Can an actual employer verify a real issuer output? | Run python3 tests/live_workflow.py on the Compose stack. Chrome downloads an award through the private issuer form and opens it on the public verifier. The original can show VALID then REVOKED; changing the award breaks authenticity. |
| Does privacy hold at the boundary? | Run node --test tests/browser-verifier.test.mjs. Observe the opaque-ID-only lookup, service failures and cancellation of stale responses. The live run checks private route isolation and assigned-only rationale. |
| Does the worker run independently? | Five real HTTP checks produce one case per alias, rule and ten-minute bucket. The live trace records candidate evidence, a completed run, an active run cancelled by the operator and the resumed queue size. Negative cases include duplicates and checks across a bucket boundary. |
| What happens after a crash or a stale restore? | Run python3 tests/restore_and_permissions.py. It restores snapshots into new quarantined databases, rejects the pre-revocation copy against a separate checkpoint and verifies the later copy. It checks DB grants and restarts the worker while stopped. |
| Does the detector identify every meaningful case? | DetectorEvaluationTest evaluates eight fixed synthetic episodes with predefined expected review outcomes. One benign repeated visit raises a case; one suspicious burst is split across windows. Report the complete confusion matrix and denominators. |
| Does holder disclosure enforce consent and preserve the reason boundary? | `JAVA_HOME="$(/usr/libexec/java_home)" sh ops/test-postgres.sh -o` passed on Dec 4: all 18 tests, zero skipped. `DisclosureAcceptance` decodes the PDF QR, races four final-view requests, tests purpose field allowlists, withdrawal, tampering, status-only manual lookup, approved public reason and assigned private notes; it records 100 warm serial request latencies in `target/disclosure-acceptance.json`. [Recorded results and limits](feature-evidence/disclosure-proof.md). |

**Auditor acceptance.** Use the PostgreSQL upgrade contract, `python3 tests/migration_restore.py`, and `python3 tests/live_workflow.py --auditor`. Verify JSON and CSV independently. Preserve an earlier head, change a copy of an actor and shorten a second copy. Record the first failing sequence in each case. Role checks, history preservation and atomic rollback are release gates. [Reproduction procedure](feature-evidence/auditor-proof.md)

**Limits.** The eight labels were authored for the capstone. They show behavior on explicit examples. They are insufficient for an institutional accuracy claim. The owner has not yet run a blinded investigator timing comparison or signed off on usefulness. Keep evidence of false alarms in the defence.

**Trace handling.** Export synthetic outcome codes, opaque evidence aliases, control generation, counts and terminal state. Keep private explanations, names and credentials out of traces. Test recordings deliberately show fictional awards through their authorized UI. Re-run after a substantive change and link the resulting artifact to the local revision.

File context — maps the SRS and risk register to the tests, release walkthrough and review evidence.

**Campus evidence.** Run `python3 tests/campus_workflow.py` against Compose for three separate issuers, claim rotation/replay, wallet isolation and refresh-family reuse. The disposable PostgreSQL contract covers concurrent redemption, changed stored grade and bulk replay. [Measured cohort run](../traces/campus-cohort.json)

**Restore evidence.** On Dec 4 `python3 tests/migration_restore.py` completed on the local Compose database. The quarantined restore preserved the recorded table counts and audit checkpoint; deliberately changed history failed verification. [Trace](../traces/audit-restore.json). The restore script is destructive only to its newly named quarantine database and must only be run against the synthetic local demo installation.
