# API endpoint guide and sample requests

This guide describes the routes implemented in the current synthetic release. The primary full workflow is the campus API (`/api/v1`). The legacy credential API (`/api/credentials`) remains available for the original demo and uses a separate token model. Requests are available in [`requests/capstone.http`](../requests/capstone.http).

## Local services and credentials

| Service | Base URL | Authentication |
|---|---|---|
| Public verifier | `http://127.0.0.1:8080` | No bearer token; only public verification routes |
| Private campus and legacy APIs | `http://127.0.0.1:8081` | Campus JWTs or distinct legacy role tokens, according to route |

Start Compose using the [README setup](../README.md#run-locally). Campus registrar login emails are `north@registrar.example`, `coast@registrar.example`, and `lake@registrar.example`; generated passwords are local `.env` values. Student examples below use a synthetic `.test` email and a conspicuously local-only sample password. Never place generated values from `.env`, live bearer tokens, raw share tokens, private keys, or database connection strings in this guide, the `.http` file, screenshots, or source control.

The request file references selected local values using VS Code REST Client's `{{$dotenv NAME}}` form. It does not contain the generated secret values. Set `DEMO_SHARE_TOKEN` only in the ignored local `.env` file when exercising the public share route; copy it from a local share creation response and remove it when finished.

## Authentication and response conventions

- `Authorization: Bearer …` uses a 15-minute campus access JWT for `/api/v1` wallet and registrar routes. `POST /api/v1/auth/refresh` rotates the refresh token; replaying a previous token revokes its family.
- Legacy issuer, registrar, reviewer, operator, and auditor routes use their own distinct configured tokens. Do not interchange them or use campus registrar passwords as legacy API tokens.
- Inputs are strict JSON objects. Campus mutations require exactly the documented fields. Credential issuance and campus award/batch creation require a UUID `Idempotency-Key`; replaying the same request returns the same result, while a changed request body returns `409`.
- The application returns `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`, and a request ID. Storage failures return `503`; private-role failures return `401` or `403` as applicable.

## Endpoint inventory

### Public verifier — port 8080

| Method and route | Purpose | Expected result |
|---|---|---|
| `GET /api/trust-keys` | Return configured public signing keys only | `200` JSON key registry |
| `GET /api/credentials/{id}/verification` | Legacy v2 current status; appends a redacted receipt | `200` with `status` (`VALID`, `REVOKED`, or `UNVERIFIABLE`); malformed UUID is `400`; storage outage is `503` |
| `POST /api/v1/public/verify/serial` | Check a campus certificate serial; returns status only | `200`; invalid input `400`; unknown/unavailable/tampered record is hidden or rejected with documented error |
| `POST /api/v1/public/verify/share` | Resolve a raw holder share token | `200` with only policy-authorized fields; invalid, expired, withdrawn, exhausted or unknown shares are not disclosed |

### Campus identity, registrar, student, and disclosure — port 8081

| Method and route | Access | Purpose and expected result |
|---|---|---|
| `POST /api/v1/auth/students` | Public on private listener | Register a student; `201`, no response body |
| `POST /api/v1/auth/login` | Public on private listener | Registrar or student login; `200` session with access token, refresh token, and expiry |
| `POST /api/v1/auth/refresh` | Refresh token in JSON | Rotate a session; `200`; missing, expired, or reused token is `401` |
| `POST /api/v1/registrar/awards` | Registrar JWT | Issue institution-scoped award with idempotency; `201` new or `200` replay, JSON award ID |
| `POST /api/v1/registrar/awards/{id}/claim-code` | Registrar JWT | Generate/rotate one-time 24-hour enrollment code; `200` with code returned once |
| `POST /api/v1/registrar/batches` | Registrar JWT | Submit bounded JSON or CSV batch with idempotency; `201` new or `200` replay |
| `GET /api/v1/registrar/batches/{id}` | Same institution's registrar JWT | Read batch result; other tenants do not see it |
| `POST /api/v1/registrar/awards/{id}/revoke` | Registrar JWT | Record signed revocation, public statement, private rationale, and assigned reviewer; requires explicit confirmation; `200` status; also available from the campus registrar page |
| `POST /api/v1/wallet/claims` | Student JWT | Redeem a claim code once; `204`; invalid/expired/replayed code returns `404` |
| `GET /api/v1/wallet?after={awardId}` | Student JWT | List only the caller's claimed awards, up to 100 per page |
| `POST /api/v1/wallet/awards/{id}/shares` | Holder's student JWT | Create purpose-scoped share; `201`, raw bearer appears only in returned verification URL |
| `GET /api/v1/wallet/awards/{id}/shares` | Holder's student JWT | List share status without raw tokens |
| `POST /api/v1/wallet/shares/{id}/withdraw` | Share owner JWT | Withdraw share; `204` |
| `POST /api/v1/wallet/awards/{id}/certificate` | Holder's student JWT | Create a scoped share and return a PDF with QR/serial; `200 application/pdf` |

Award fields are `degreeLevel`, `fieldOfStudy`, `awardDate` (`YYYY-MM-DD`), `studentName`, `enrollmentReference`, and `grade`. Allowed degree levels are `BACHELORS`, `MASTERS`, `PHD`, `DIPLOMA`, and `POSTGRAD_CERTIFICATE`. Share purposes are `EMPLOYMENT`, `GRAD_ADMISSIONS`, and `PUBLIC_PORTFOLIO`; grade/reference fields are permitted only for graduate admissions. Share policy fields are `purpose`, `showGrade`, `showReference`, `expiresInDays`, and `maxViews`.

Revocation requires `reasonCode`, `publicReason`, `internalNotes`, `reviewer`, and boolean `confirmPublicStatement: true`. Campus reason codes are `ISSUANCE_ERROR`, `FRAUDULENT_ADMISSION`, `ACADEMIC_MISCONDUCT`, and `AWARD_REPLACED`. The assigned reviewer alone can read private notes.

The campus registrar page prefills the award ID after issuance and also accepts an existing campus award UUID from the same institution. It requires a public statement, separate private notes, reviewer assignment, a confirmation checkbox, and a final confirmation dialog before submitting. The endpoint enforces institution scope and preserves the original signed award. The older `/api/credentials/{id}/revocations` route is for legacy v2 credentials and uses a different token and request format.

### Review, investigation, and audit — port 8081

| Method and route | Access | Purpose |
|---|---|---|
| `GET /api/reviews/campus` | Assigned reviewer token | List campus awards assigned to that reviewer |
| `GET /api/reviews/campus/{awardId}` | Assigned reviewer token | Read revocation reason and related investigation cases; successful detail reads are audited |
| `POST /api/reviews/campus/{awardId}/cases/{caseId}/disposition` | Assigned reviewer token | Set `BENIGN` or `FOLLOW_UP`; `204` |
| `GET /api/operator/runs` | Operator token | Read queue counts, stop state, and recent runs |
| `GET /api/operator/runs/{runId}` | Operator token | Reconstruct run evidence and terminal result |
| `POST /api/operator/stop` / `POST /api/operator/resume` | Operator token | Persist stop/resume state and generation; response returns the new state |
| `GET /api/auditor/chain/verify` | Auditor token | Verify ordered audit chain and report its proof head |
| `GET /api/auditor/events/export?format=json` or `csv` | Auditor token | Export a bounded snapshot with verification headers; unsupported format is `400` |

The detector is deterministic and rules-based. Five distinct revoked-check receipts for one alias in one ten-minute UTC bucket can open a case. The investigator does not automatically revoke credentials or decide misconduct. The stop control is durable; new public checks continue to queue while the worker is stopped.

### Legacy credential API — port 8081

| Method and route | Access | Purpose |
|---|---|---|
| `POST /api/credentials` | Issuer token | Issue legacy v2 signed JWS; JSON `recipientReference` and `award`, UUID idempotency key; `201` new or `200` replay |
| `POST /api/credentials/{id}/revocations` | Legacy registrar token | Revoke a legacy award with `code`, `rationale`, and optional `reviewer` |
| `GET /api/audit` | Legacy registrar token | Read up to 100 recent lifecycle events |
| `GET /api/reviews` and `GET /api/reviews/{id}` | Assigned reviewer token | List/read legacy assigned review records |
| `POST /api/reviews/cases/{id}/disposition` | Assigned reviewer token | Record `BENIGN` or `FOLLOW_UP` decision |

Legacy revocation codes are `ISSUANCE_ERROR`, `DUPLICATE_AWARD`, `ELIGIBILITY_WITHDRAWN`, and `AWARD_REPLACED`. Legacy credentials are a separate demonstration path; they do not populate the campus wallet.

## Sample workflow and adverse cases

Open `requests/capstone.http` with VS Code REST Client after starting Compose. The request sequence demonstrates public trust keys, campus registrar authentication, award issuance, claim-code issuance, student registration/login/claim, wallet access, share creation, serial verification, revocation, reviewer access, operator stop/resume, audit verification/export, and legacy issuance. It also includes unauthenticated, forbidden-role, and malformed-input examples.

Use only `.test` identities and the local `.env` generated for Compose. The file references secrets by environment variable; do not replace those references with literal passwords or bearer tokens. For screenshot evidence, hide actual `Authorization` values and raw share tokens even when the underlying record is synthetic. See [`Screenshots/README.md`](../Screenshots/README.md) for the capture index and pending items.

## Contract references

- [Software requirements](software-requirements.md) — endpoint contracts, auth, expected failures, and acceptance evidence.
- [Campus operations](campus-operations.md) — issuance, claims, batch, holder sharing, and security boundaries.
- [System design](system-design.md) and [ERD](erd.md) — service boundaries, schema relationships, and data flow.
- [Evaluation plan](evaluation-plan.md) — test commands, adverse cases, and evidence limits.

File context — documents implemented HTTP interfaces for reviewers and contributors. Depends on route/controller behavior in `src/main/java/org/flexisaf/credentials`; serves local API evaluation and screenshot capture.
