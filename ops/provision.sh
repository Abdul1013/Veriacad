#!/bin/sh
# PostgreSQL entrypoint, invoked on a fresh volume by Compose; supplies least-privilege runtime roles.
set -eu
if [ -n "${DATABASE_URL:-}" ]; then
  set -- "$DATABASE_URL"
else
  set -- -U "$POSTGRES_USER" -d "$POSTGRES_DB"
fi
psql "$@" -v ON_ERROR_STOP=1 \
  -v public_password="$PUBLIC_DB_PASSWORD" -v private_password="$PRIVATE_DB_PASSWORD" \
  -v worker_password="$WORKER_DB_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE award_public LOGIN PASSWORD %L', :'public_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='award_public');
\gexec
ALTER ROLE award_public LOGIN PASSWORD :'public_password';
SELECT format('CREATE ROLE award_private LOGIN PASSWORD %L', :'private_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='award_private');
\gexec
ALTER ROLE award_private LOGIN PASSWORD :'private_password';
SELECT format('CREATE ROLE award_worker LOGIN PASSWORD %L', :'worker_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='award_worker');
\gexec
ALTER ROLE award_worker LOGIN PASSWORD :'worker_password';
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT SELECT ON run_receipts,run_cases TO award_private;
GRANT INSERT ON run_receipts,run_cases TO award_worker;
GRANT SELECT ON public_status TO award_public;
GRANT INSERT(event_id,alias,outcome) ON verification_events TO award_public;
GRANT SELECT ON demo_recipients,credentials,credential_audit_events,review_items,investigation_cases,case_evidence,worker_control,worker_runs,verification_events TO award_private;
GRANT INSERT ON credentials,credential_audit_events,review_items,review_access TO award_private;
GRANT UPDATE(lifecycle_status,lifecycle_key_id,lifecycle_signature) ON credentials TO award_private;
GRANT UPDATE(disposition) ON investigation_cases TO award_private;
GRANT UPDATE ON worker_control,worker_runs TO award_private;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA public TO award_private;
GRANT SELECT,UPDATE(lock_marker) ON worker_fence TO award_private,award_worker;
GRANT SELECT ON worker_control,verification_events,investigation_cases,case_evidence,worker_runs TO award_worker;
GRANT UPDATE(processed,attempts) ON verification_events TO award_worker;
GRANT INSERT ON investigation_cases,case_evidence,worker_runs TO award_worker;
GRANT UPDATE(stage,reason,event_count,case_count,finished_at) ON worker_runs TO award_worker;
SQL
