# Submission screenshots

This folder is reserved for genuine screenshots captured from the local synthetic Compose environment. The local Compose services are running and the public trust-key endpoint was opened successfully in the browser. 

## Capture checklist

| File                                  | Evidence to capture                                                                                       | Redaction requirements                                                               | Status            |
| ------------------------------------- | --------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ | ----------------- |
| `01-public-verification.png`        | Public verifier/API request and status-only response                                                      | No cookies, request secrets, or real learner data                                    | Pending capture   |
| `02-registrar-issue-and-claim.png`  | Registrar API request, idempotency header name, issue response, one-time-code flow                        | Hide `Authorization`, password, and raw claim code                                 | Pending capture   |
| `03-holder-share-and-verify.png`    | Purpose-scoped share and public verification response                                                     | Hide access token and raw share token; keep synthetic claims only                    | Pending local app |
| `04-revocation-review-boundary.png` | Revocation outcome and assigned reviewer view; show denial for unassigned reviewer if safely reproducible | Use fictional rationale only; never show local token values                          | Pending local app |
| `05-operator-audit-evidence.png`    | Worker monitor/stop state and audit verification response                                                 | Do not expose credentials or database connection details                             | Pending local app |
| `06-tableplus-schema.png`           | TablePlus schema tree and a small synthetic table view                                                    | Hide connection dialog/host credentials; avoid private notes and bearer/share tokens | Pending local app |

## Safe capture procedure

1. Start the local Compose stack using the README and confirm the public, private, worker, and database services are healthy.
2. Use only the generated local synthetic records. Run examples from [`requests/capstone.http`](../requests/capstone.http) and follow [`docs/api-guide.md`](../docs/api-guide.md).
3. Capture the actual request/response or UI state. Replace or hide all bearer values, passwords, claim/share codes, and connection credentials before saving an image.
4. Use TablePlus for the database view. Show the schema or synthetic rows needed to support the ERD, never connection secrets or private case notes.
5. Review each image at full resolution, confirm it contains no secret or personal data, then update this index from `Pending` to `Captured` with the capture date and local revision.

**Current evidence state:** none of the image files listed above exists yet. The local app and endpoint have been checked, but this index is not a substitute for captured evidence. The database service does not publish a host port in the standard Compose file, so TablePlus must not be described as connected until a genuine database UI capture is made.
