# Risk register

Likelihood and impact use Low / Medium / High. Residual risk remains after the planned control. Update status with actual evidence; these are initial assessments.

| Risk | L/I; trigger | Owner | Mitigation and evidence | Contingency | Residual |
|---|---|---|---|---|---|
| Restoring an old snapshot resurrects a revoked award | M/H; restore predates revocation | Operator | Reconcile with separately retained revocation evidence before reopening; rehearse restore | Keep public status unavailable until reconciliation | M |
| Key rotation makes old files untrusted or private key is exposed | M/H; missing key ID, bad pairing or compromise | Issuer/security owner | Versioned key IDs, public-key retention, private secret outside deployment, rotation test | Freeze issuance; rotate key and preserve retired public key | M |
| Verifier trusts a substituted key from the same compromised origin | M/H; hosting/TLS origin or trust-key configuration is changed | Owner/security reviewer | Publish key fingerprint through an independently trusted channel; review deployment trust bootstrap and key rotation evidence | Pause verification and tell employers to treat status as unavailable until trust is re-established | M |
| Recipient details leak in telemetry | M/H; name appears in URL, response, log, case or trace | Developer/privacy reviewer | Browser-side file verification, status ID only, event allowlist and synthetic canary search | Block release; remove artifact and assess exposure | L |
| Revocation transition and audit diverge | L/H; DB interruption during change | Developer | Single PostgreSQL transaction, row lock, unique event constraint and rollback test | Restore from transaction-consistent backup; disclose audit coverage gap | L |
| Detector false positives/noisy cases | M/M; benign retries or shared gateway | Reviewer | Distinct IDs, fixed ten-minute window, labeled benign/suspicious held-out episodes and metrics | Tune versioned rule; human closes cases | M |
| Worker commits after stop | M/H; late worker response crosses stop boundary | Operator/developer | Durable generation fence checked under same DB lock as case/checkpoint commit; stop-at-commit test | Keep worker disabled; reconcile run evidence manually | M |
| Worker privilege permits credential mutation | L/H; grants too broad | DBA/security owner | Separate DB role and denied issue/revoke tests under worker credentials | Disable worker credentials and rotate grants | L |
| Free-tier cold start/quota or missed schedule | H/M; hosted service not ready by Dec 5 | Owner | Early deployment check; reserve Dec 5–6; keep Compose reproduction | Submit verified local demo and disclose host deferral | M |
| Audit records mutable by DB administrator | M/H; privileged DBA alters rows | Owner | Limit claim to runtime-role guarantees; separate retained revocation record where feasible | Disclose trust boundary; do not claim tamper-proof ledger | M |
| Co-located checkpoint rewritten or tail lost | M/H; export shrinks or prior head differs | Auditor | Compare the prefix against a checkpoint held independently; record capture time and custody | Quarantine restored data pending investigation | M |
| Serializing appends slows a busy cohort | M/M; rising commit wait or export limit | Developer/operator | Test concurrent append and bound snapshots; benchmark real batches before enabling bulk | Keep batch processing bounded and schedule partition design review | M |
| New sharing or network signals reveal learner data | M/H; private field enters share, log or provider DTO | Product/security owner | Separate approved public statement from reviewer notes; minimize signals at trusted ingress; validate aggregate provider contract | Disable affected feature and investigate | M |

## Guidance mapping

- **OWASP API Security Top 10 (2023):** API1 object authorization (credential IDs and assigned cases), API2 authentication, API3 property exposure (status response only), API4 resource consumption (request/report/worker limits), API5 function authorization (issuer/registrar/operator separation), API10 unsafe downstream/provider handling (no model in release).
- **NIST SSDF SP 800-218 v1.1:** define/track security requirements and risks, protect signing keys/build artifacts, review architecture and dependencies, test security controls and preserve reproducible defect/fix evidence.
- Observed evidence is indexed in [the local acceptance record](../traces/acceptance.md). Hosted risk and personal acceptance remain open. Guidance mapping is not a certification claim.

**File context** — Depends on design, trust boundaries and release constraints. Serves sprint reviews, threat review and release decisions.

**Enrollment-code delivery.** A stolen unclaimed code can bind awards to the wrong account. The registrar owns secure delivery and rotation. Codes expire in 24 hours and hashes are stored. Account recovery, institutional identity assurance and production key custody remain open.
