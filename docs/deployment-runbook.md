# Render Deployment Runbook

This runbook covers the deployed Render production MVP in [`render.yaml`](../render.yaml), which the owner reports is limited to synthetic/test data. The last recorded deployment issue was Dec 6, 2026: migrations reached V7, then the public, admin and investigator services restarted with exit status 128. The owner now reports a successful deployment. This workspace could not resolve the Render hosts during the Dec 7 documentation update, so it could not independently check current service health or run a hosted workflow. Treat the Dec 6 failure as historical and use a fresh hosted smoke check before making uptime or service-readiness claims.

## What the Blueprint creates

| Resource | Plan in Blueprint | Role and caveat |
|---|---|---|
| `vericred-public` | Free web | Public credential verifier. It may spin down after 15 minutes idle and can take about a minute to wake. |
| `vericred-db` | Free PostgreSQL | 1 GB storage; expires after 30 days; no backups. Use synthetic demo data and export it before expiry. |
| `vericred-admin` | Paid 0.5 CPU / 512 MB web | Registrar, student wallet, reviewer, operator and auditor UI/API. It has a public Render hostname; application authentication protects role APIs. |
| `vericred-investigator` | Paid 0.5 CPU / 512 MB worker | Background rules-based investigation; no inbound HTTP listener. |

The full application is **not free on Render**. Render Free does not support private services or background workers, and its free database expires after 30 days. The admin and worker services in this Blueprint use paid plans. Review the service plans and current billing in the Render dashboard; editing this repository does not create or change Render resources by itself.

Render's free web plan has an ephemeral filesystem, so uploads and local files are not durable. The application stores system records in PostgreSQL. Render may restart free web services, and free PostgreSQL has no backup support. This is suitable for a short synthetic demo, not reliable hosting or real learner data.

## Security boundary and deployment trade-off

The local Compose deployment keeps administration on loopback and uses separate database roles for public, private and worker processes. Render's free web tier cannot expose an externally usable admin UI through a private service, so `vericred-admin` is a paid **public web service** protected by the app's campus JWT/session checks and role tokens. This removes the network-level private listener boundary. Keep the deployed environment synthetic, review the public admin exposure, and verify current authorization behavior.

The Blueprint gives each app profile its least-privilege database login. Each service selects its startup profile through `SERVICE_PROFILE`; the Docker image entrypoint runs directly without a Render Docker Command override. Render injects the database owner connection string for the startup wrapper to derive the JDBC address and, for migrations, create the three runtime roles and run Flyway. The wrapper removes the owner connection string before starting the Java runtime. Workspace operators can still view configured environment values in Render, so limit workspace membership and access.

All services are assigned to Frankfurt to keep them in one Render region. Render currently lists Frankfurt, Singapore and US regions; Frankfurt is a starting choice for Lagos access, not a latency claim. Measure the real route from intended users before relying on it.

## Prepare signing and session keys

Install OpenSSL and run this locally before creating the Blueprint:

```sh
python3 ops/render_keys.py .env.render
```

The script writes fresh key registries and a session secret to an owner-only `.env.render` file, without printing the values. `.env.render` is ignored by Git. Enter these six values into the initial Render Blueprint prompts for `CAMPUS_SESSION_SECRET`, `CAMPUS_SIGNING_KEYS`, `CAMPUS_VERIFY_KEYS`, `CREDENTIAL_KEY_ID`, `CREDENTIAL_PRIVATE_KEY` and `CREDENTIAL_TRUSTED_PUBLIC_KEYS`. Never commit or share this file. Render generates the database role passwords, demo role tokens and synthetic registrar passwords.

## Apply the Blueprint

1. Connect the repository to Render and sync the root `render.yaml` Blueprint.
2. Review the service plans and current total price before applying any Blueprint changes. The admin web service and investigator worker are paid; Free PostgreSQL expires after 30 days.
3. On initial Blueprint creation, provide the six values generated above for the `sync: false` settings. Later key rotation requires a planned rollout of matching private and public registries; do not regenerate keys just to troubleshoot a deploy.
4. Confirm the latest configuration sets `SERVICE_PROFILE` to `private`, `public` or `worker` for the corresponding service and has no manual Docker Command override. The Docker entrypoint emits a non-secret startup line for each mode.
5. The admin pre-deploy command creates runtime roles, bootstraps the V2 baseline tables on an empty database, applies Flyway migrations V3 onward, and grants profile permissions. The baseline bootstrap is transactional and runs only when none of its 14 expected tables/views exist; a partial baseline is rejected for review. The public and worker entrypoints wait for the schema to become ready.
6. If Render reports no runtime application logs, check that the latest commit/Blueprint sync is active and the Docker Command override is cleared. Look for `Render entrypoint started` and `Database schema is ready` in the service logs. If the entrypoint runs but Java fails, retain the first Spring exception while redacting secrets and database URLs.
7. Accept the deployment only when all three app services remain healthy. Check the public service's `/api/trust-keys` endpoint and confirm it contains public keys only. Do not publish a private signing key or database owner URL.
8. Use the `vericred-admin` Render URL for private workflows. Its pages are internet reachable; authenticate with the right account or role credential and never put a token in a shared link.

Render Free web services sleep after 15 idle minutes and Render free databases expire 30 days after creation. Export the synthetic database before expiry. The Blueprint does not automate offsite backups, alerting, or recovery of an expired database.

## AI feature status

The deployed investigation flow is a deterministic rules-based baseline. It consumes minimized verification events, opens evidence-linked review cases and leaves decisions to a human reviewer. No model API key is requested by the Blueprint, no LLM call is made, and a provider-integrated AI feature is not implemented. Do not describe this deployment as having a working model integration.

## Release limits

The owner reports that the MVP is deployed, but this workspace could not independently verify current health or complete a hosted acceptance run. Keep the dataset synthetic, export and rehearse restoration before the free database expires, and record the service plans, deploy revision, migration result, current startup/health outcome, and observed adverse cases in the submission evidence. Local test results do not establish hosted uptime, scale or recovery.
