# Campus identities, wallet and cohort issuance

The campus API runs on the private listener. The original roster/JWS workflow and auditor demo are preserved in local commit `1d1b8ce`. Existing v2 credentials stay in their original tables. The wallet uses separate institution-bound Ed25519 keys for three fictional universities.

## Start and claim an award

Run `python3 ops/dev_settings.py --extend` once on an existing installation, then `docker compose up -d --build`. New installations use the regular settings generator. Flyway provisions the tables and a one-shot bootstrap creates a registrar per institution. Passwords and signing keys live in the private local configuration. Copy the correct generated registrar password locally. The addresses are `north@registrar.example`, `coast@registrar.example` and `lake@registrar.example`.

1. A registrar signs in through `POST /api/v1/auth/login` with JSON email and password. Send its access token as a bearer on campus registrar requests.
2. Issue an award with `POST /api/v1/registrar/awards`, a UUID Idempotency-Key and the fields below. The response contains its UUID. Replaying the same key and body returns the same award. A changed body returns 409.
3. Request `POST /api/v1/registrar/awards/{id}/claim-code`. Transfer the one-time code to the intended graduate through a trusted channel. It expires after 24 hours. Rotating a code immediately invalidates its predecessor.
4. The graduate opens **Graduate wallet** on the private listener. Create a student account, sign in and claim one code per enrollment. The wallet lists all signed awards tied to those enrollments, across universities. Scan the next page with the returned cursor when more than 100 records exist.

```json
{"degreeLevel":"MASTERS","fieldOfStudy":"Computer Science","awardDate":"2026-11-30","studentName":"Synthetic Graduate","enrollmentReference":"DEMO-2026-019","grade":"4.00"}
```

An enrollment reference is a synthetic registrar reference within its institution. A student account proves control of the one-time code. Registrar delivery to the correct graduate is an explicit trust dependency. Graduation and enrollment fixtures must remain synthetic.

## API and security contracts

Student registration uses `POST /api/v1/auth/students`. Refresh using `POST /api/v1/auth/refresh` with a refreshToken. The private service verifies the access JWT's type, algorithm, issuer, audience, signature and 15-minute expiry. Argon2id protects stored passwords. Refresh tokens are 256 random bits, stored by hash, single-use and part of a seven-day family. Reusing an older token invalidates that family. Existing access tokens expire at their original deadline. The browser stores its session in memory and asks for sign-in again on expiry.

Spring Security applies role guards at the campus request and controller boundaries. Every registrar query scopes to the authenticated institution. A student's wallet scopes to the authenticated holder. Claim redemption is one conditional database update. Wrong, expired, superseded and already-claimed codes return 404. Registrar credentials and legacy demo tokens are separate. Wallet reads reconstruct the claims and verify their institution's signature before returning any fields. An integrity failure returns 409 and suppresses the result.

The trusted key registry is loaded from installation configuration. Issuance signs versioned RFC 8785 JSON with the institution's Ed25519 private key. The active key convention in this release is `<institution>.v1`. Retain public keys for previously issued credentials when implementing issuer rotation. [Canonicalizer implementation](https://github.com/erdtman/java-json-canonicalization)

## Bulk upload

Use `POST /api/v1/registrar/batches` with a UUID Idempotency-Key and either a JSON array or UTF-8 RFC 4180 CSV with the six award columns shown above. A request accepts up to 1 MiB and 1,000 rows. Changed media type or bytes with the same key returns 409. An invalid document or header fails before issuance. Invalid individual awards and duplicate rows receive row-numbered errors, while valid rows are signed. A report stores opaque award IDs and error codes. Fetch it using `GET /api/v1/registrar/batches/{id}` with the same institution's registrar identity.

The batch is synchronous. The completed outcome and valid awards commit in a single transaction. A storage failure rolls the transaction back. Safe retry uses the original idempotency key. Each issued award and the completed batch enter the existing audit chain. Increasing the bound requires measuring signer time, database lock duration and HTTP timeouts first.

[Local batch measurement](../traces/campus-cohort.json) · [Reproduction workflow](../tests/campus_workflow.py)
