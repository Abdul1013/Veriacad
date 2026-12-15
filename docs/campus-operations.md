# Campus identities, wallet and cohort issuance

The campus API runs on the private listener. The original roster/JWS workflow and auditor demo are preserved in local commit `1d1b8ce`. Existing v2 credentials stay in their original tables. The wallet uses separate institution-bound Ed25519 keys for three fictional universities.

## Start and claim an award

Run `python3 ops/dev_settings.py --extend` once on an existing installation if the campus settings are missing, then `docker compose up -d --build`. New installations use `python3 ops/dev_settings.py` to create `.env` before starting Compose. Flyway provisions the tables and a one-shot bootstrap creates a registrar per institution. Passwords and signing keys live in the private local configuration. Copy the correct generated registrar password locally. The addresses are `north@registrar.example`, `coast@registrar.example` and `lake@registrar.example`.

Open `http://127.0.0.1:8081/campus-registrar.html` to issue campus awards and create a claim code. The legacy `http://127.0.0.1:8081/issue.html` form uses the distinct `ISSUER_TOKEN` and creates v2 demonstration credentials that do not enter the campus student wallet. Entering a campus registrar password in that old form returns 401.

1. A registrar signs in through `POST /api/v1/auth/login` with JSON email and password. Send its access token as a bearer on campus registrar requests.
2. Issue an award with `POST /api/v1/registrar/awards`, a UUID Idempotency-Key and the fields below. The response contains its UUID. Replaying the same key and body returns the same award. A changed body returns 409.
3. Request `POST /api/v1/registrar/awards/{id}/claim-code`. Transfer the one-time code to the intended graduate through a trusted channel. It expires after 24 hours. Rotating a code immediately invalidates its predecessor.
4. The graduate opens **Graduate wallet** on the private listener. Create a student account, sign in and claim one code per enrollment. The wallet lists all signed awards tied to those enrollments, across universities. Scan the next page with the returned cursor when more than 100 records exist.

```json
{"degreeLevel":"MASTERS","fieldOfStudy":"Computer Science","awardDate":"2026-11-30","studentName":"Synthetic Graduate","enrollmentReference":"DEMO-2026-019","grade":"4.00"}
```

## Registrar revocation

After signing in at the campus registrar page, use **Revoke a campus award**. Enter the campus award UUID (it is prefilled for an award issued in the current session), select one of the supported reason codes, write a factual public statement and separate private reviewer notes, then assign `reviewer-a` or `reviewer-b`. Check the confirmation statement and accept the final browser confirmation. The API returns `REVOKED` on success. The award's signed current status changes; the original award is retained. Manual serial checks show status only, while a valid holder-authorized share may also show the public statement. Only the assigned reviewer can read the private notes. An award from another institution is unavailable to the signed-in registrar, and an already-revoked award cannot receive a different decision.

The same operation is available through `POST /api/v1/registrar/awards/{id}/revoke`; the complete request example is in [`requests/capstone.http`](../requests/capstone.http). Do not use the legacy `/api/credentials/{id}/revocations` route or `REGISTRAR_TOKEN` for campus awards.

An enrollment reference is a synthetic registrar reference within its institution. A student account proves control of the one-time code. Registrar delivery to the correct graduate is an explicit trust dependency. Graduation and enrollment fixtures must remain synthetic.

## API and security contracts

Student registration uses `POST /api/v1/auth/students`. Refresh using `POST /api/v1/auth/refresh` with a refreshToken. The private service verifies the access JWT's type, algorithm, issuer, audience, signature and 15-minute expiry. Argon2id protects stored passwords. Refresh tokens are 256 random bits, stored by hash, single-use and part of a seven-day family. Reusing an older token invalidates that family. Existing access tokens expire at their original deadline. The browser stores its session in memory and asks for sign-in again on expiry.

Spring Security applies role guards at the campus request and controller boundaries. Every registrar query scopes to the authenticated institution. A student's wallet scopes to the authenticated holder. Claim redemption is one conditional database update. Wrong, expired, superseded and already-claimed codes return 404. Registrar credentials and legacy demo tokens are separate. Wallet reads reconstruct the claims and verify their institution's signature before returning any fields. An integrity failure returns 409 and suppresses the result.

The trusted key registry is loaded from installation configuration. Issuance signs versioned RFC 8785 JSON with the highest configured institution key version; verification retains public keys for previous versions. Local demo rotation on Dec 5 moved COAST and LAKE issuance to v2 while preserving their v1 verification keys. [Rotation trace](../traces/campus-key-rotation.json) · [Canonicalizer implementation](https://github.com/erdtman/java-json-canonicalization)

## Bulk upload

Use `POST /api/v1/registrar/batches` with a UUID Idempotency-Key and either a JSON array or UTF-8 RFC 4180 CSV with the six award columns shown above. A request accepts up to 1 MiB and 1,000 rows. Changed media type or bytes with the same key returns 409. An invalid document or header fails before issuance. Invalid individual awards and duplicate rows receive row-numbered errors, while valid rows are signed. A report stores opaque award IDs and error codes. Fetch it using `GET /api/v1/registrar/batches/{id}` with the same institution's registrar identity.

The batch is synchronous. The completed outcome and valid awards commit in a single transaction. A storage failure rolls the transaction back. Safe retry uses the original idempotency key. Each issued award and the completed batch enter the existing audit chain. Increasing the bound requires measuring signer time, database lock duration and HTTP timeouts first.

[Local batch measurement](../traces/campus-cohort.json) · [Reproduction workflow](../tests/campus_workflow.py)

## Holder sharing and public checks

The wallet can create a purpose-scoped share, list its status and withdraw it. The policy separates purpose, grade/reference visibility, expiry and maximum views. Employment and portfolio shares cannot include grade or enrollment reference. A certificate endpoint generates a one-page PDF with a QR and printable serial/checksum. The public listener has share-token and serial-check routes. A valid share for a revoked award may return the approved public statement. Manual serial lookup returns status only. Reviewer notes remain behind the assigned-reviewer endpoint.

The V7 migration adds signed status assertions and private decisions. It preserves awards by queueing only verified awards for private startup backfill. The share verifier consumes a view in one conditional SQL update. Public reads append only alias and outcome to the existing receipt queue. See the [data model and user journey](system-design.md#campus-data-model-and-user-journey).

**Observed acceptance, Dec 4:** `JAVA_HOME="$(/usr/libexec/java_home)" sh ops/test-postgres.sh -o` passed all 18 tests (zero failures, errors or skips), including the PostgreSQL-backed HTTP contracts and four H2 lifecycle checks. Acceptance decoded the QR from the rendered one-page PDF, raced a one-view share, checked withdrawal and claim tamper behavior, separated public and reviewer reasons, checked assigned-only notes, and made 100 sequential warm serial checks. The V7 migration was then applied to the backed-up local Compose database. A quarantined restore preserved all nine compared row counts and 15 forbidden ledger grants; the retained head at sequence 48 verified, while an altered restore failed at sequence 1. [Disclosure evidence](feature-evidence/disclosure-proof.md) · [Acceptance trace](../traces/disclosure-acceptance.json) · [Restore trace](../traces/audit-restore.json).

This is local synthetic acceptance evidence. The owner reports the production MVP is now deployed on Render for synthetic/test data; the local checks above do not establish hosted availability. General rate limiting, cold/concurrent benchmarks, production key custody, hosted restore evidence and current service health checks remain open. The local database backup stays private and out of source control.
