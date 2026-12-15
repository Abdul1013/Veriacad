# Local acceptance · 2 December 2026

**Source snapshot:** `65965a8`. The original December 1 H2 note is historical. The release checks below ran against PostgreSQL 16.13 and the v2 runtime. The tests and demonstration used synthetic participants.

| Executed check | Observed outcome |
|---|---|
| `sh ops/test-postgres.sh -o` | Maven ran 13 tests, zero failures, zero errors, zero skipped. Four HTTP contract methods used PostgreSQL and four used H2. The remaining tests exercised signatures, key rotation, grouping and labeled episodes. Offline Maven requires a populated cache. |
| `node --test tests/browser-verifier.test.mjs` | Three passed. Changed claims, key-service failure, status outage, unsupported files, privacy and superseded file selection were covered. |
| `python3 tests/live_workflow.py` | A real Java-issued award passed in Chrome. The changed file failed. A real registrar decision appeared for its assignee. The other reviewer was denied. Actual verification requests generated a case and a reviewer disposition. The monitor recorded cancellation and a drained queue after resume. [Detailed trace](live-investigation.json) |
| `python3 tests/restore_and_permissions.py` | Older backup rejected, newer backup reconciled, five forbidden DB grants checked and worker stop persisted across restart. [Report](restore-and-grants.json) |
| `DetectorEvaluationTest` | Eight synthetic episodes yielded TP 2, FP 1, TN 4 and FN 1. Precision and recall are both 2/3 on this small authored set. [Results](detector-evaluation.json) |

The captioned video records a separate successful run. Its generated IDs differ from the latest trace. Evidence omits bearer tokens, raw credentials and private explanations. The Git revision identifies implementation sources; fixtures and captured evidence ship in the subsequent local release commit.

This dated record covers local acceptance only; it does not establish hosted access, free-tier latency or public submission-link checks. As of Dec 7, 2026, the owner reports the production MVP deployed on Render for synthetic/test data. Current hosted health and owner acceptance are separate follow-up evidence and are not represented by these local results.
