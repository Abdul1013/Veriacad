#!/bin/sh
set -eu

mode=${1:-${SERVICE_PROFILE:-unset}}
trap 'exit_code=$?; if [ "$exit_code" -ne 0 ]; then echo "Render entrypoint failed (mode=$mode, exit=$exit_code)." >&2; fi' EXIT
echo "Render entrypoint started (mode=$mode)."

database_url=${DATABASE_URL:?Render Postgres connection string is required}
without_scheme=${database_url#*://}
authority=${without_scheme%%/*}
database=${without_scheme#*/}
database=${database%%\?*}
host_port=${authority##*@}
if [ "$authority" = "$without_scheme" ] || [ -z "$database" ] || [ "$host_port" = "$authority" ]; then
  echo "Render Postgres connection string is malformed." >&2
  exit 1
fi
jdbc_url="jdbc:postgresql://${host_port}/${database}?sslmode=require"

wait_for_schema() {
  attempts=0
  until psql "$database_url" -XAt -v ON_ERROR_STOP=1 -c \
      "SELECT to_regclass('public.public_status') IS NOT NULL" 2>/dev/null | grep -qx t; do
    if [ "$attempts" -ge 90 ]; then
      echo "Database schema did not become ready; inspect the migration service." >&2
      exit 1
    fi
    sleep 2
    attempts=$((attempts + 1))
  done
  echo "Database schema is ready."
}

bootstrap_base_schema() {
  baseline_objects=$(psql "$database_url" -XAt -v ON_ERROR_STOP=1 -c "
    SELECT count(*)
    FROM unnest(ARRAY[
      'demo_recipients','credentials','credential_audit_events','public_status',
      'review_items','review_access','verification_events','worker_fence',
      'worker_control','worker_runs','investigation_cases','case_evidence',
      'run_receipts','run_cases'
    ]) AS expected(name)
    WHERE to_regclass('public.' || name) IS NOT NULL
  ")
  if [ "$baseline_objects" -eq 0 ]; then
    echo "Initializing the V2 baseline schema before Flyway migrations."
    psql "$database_url" -X -1 -v ON_ERROR_STOP=1 \
      -f /app/render-schema.sql \
      -f /app/render-investigation.sql \
      -f /app/render-run-evidence.sql
  elif [ "$baseline_objects" -ne 14 ]; then
    echo "Database has a partial V2 baseline ($baseline_objects of 14 expected objects); refusing migration." >&2
    exit 1
  fi
}

case "$mode" in
  migrate)
    echo "Preparing database migration."
    for name in PUBLIC_DB_PASSWORD PRIVATE_DB_PASSWORD WORKER_DB_PASSWORD \
        CAMPUS_NORTH_PASSWORD CAMPUS_COAST_PASSWORD CAMPUS_LAKE_PASSWORD; do
      if ! printenv "$name" | grep -q .; then
        echo "Missing required migration setting: $name" >&2
        exit 1
      fi
    done
    psql "$database_url" -X -v ON_ERROR_STOP=1 \
      -v public_password="$PUBLIC_DB_PASSWORD" \
      -v private_password="$PRIVATE_DB_PASSWORD" \
      -v worker_password="$WORKER_DB_PASSWORD" \
      -f /app/render-create-roles.sql
    bootstrap_base_schema
    SPRING_DATASOURCE_URL="$jdbc_url" DATABASE_USER="$MIGRATOR_DB_USER" \
      DATABASE_PASSWORD="$MIGRATOR_DB_PASSWORD" SPRING_PROFILES_ACTIVE=migrate \
      java -jar /app/service.jar
    DATABASE_URL="$database_url" POSTGRES_USER="$MIGRATOR_DB_USER" \
      POSTGRES_DB="${DATABASE_NAME:-credentials_v2}" sh /app/render-provision.sh
    ;;
  public|private|worker)
    wait_for_schema
    profile=$mode
    export SPRING_DATASOURCE_URL="$jdbc_url"
    export SPRING_PROFILES_ACTIVE="$profile"
    if [ "$profile" = private ]; then
      if [ -z "${PUBLIC_EXTERNAL_HOST:-}" ]; then
        echo "Missing public service hostname." >&2
        exit 1
      fi
      export CAMPUS_PUBLIC_ORIGIN="https://${PUBLIC_EXTERNAL_HOST}"
      export CAMPUS_STATE_BACKFILL=true
      unset CAMPUS_NORTH_PASSWORD CAMPUS_COAST_PASSWORD CAMPUS_LAKE_PASSWORD
      unset PUBLIC_DB_PASSWORD WORKER_DB_PASSWORD MIGRATOR_DB_PASSWORD
    fi
    unset DATABASE_URL MIGRATOR_DB_USER
    echo "Launching Spring Boot profile: $profile."
    exec java -jar /app/service.jar
    ;;
  *)
    echo "Usage: render-entrypoint.sh migrate|public|private|worker" >&2
    exit 2
    ;;
esac
