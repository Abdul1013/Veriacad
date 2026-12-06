#!/bin/sh
# Back up the live synthetic/production DB, apply migrations, and start the Compose release.
set -eu
cd "$(dirname "$0")/.."
umask 077

compose() {
    docker compose -f compose.yaml -f compose.release.yaml "$@"
}

python3 ops/check_release_config.py .env
compose config --quiet
compose up -d --wait postgres

mkdir -p .local/backups
stamp=$(date -u +%Y%m%dT%H%M%SZ)
backup=".local/backups/pre-release-${stamp}.dump"
if [ -e "$backup" ]; then
    echo "A backup already exists for this timestamp; refusing to overwrite it." >&2
    exit 1
fi
compose exec -T postgres pg_dump -U postgres -d credentials_v2 -Fc > "$backup"
test -s "$backup"
sha256sum "$backup" > "$backup.sha256"

compose up -d --build
attempt=0
until curl -fsS --max-time 5 http://127.0.0.1:8080/api/trust-keys >/dev/null 2>&1 \
    && curl -fsS --max-time 5 http://127.0.0.1:8081/ >/dev/null 2>&1; do
    if [ "$attempt" -ge 45 ]; then
        compose ps >&2
        echo "Release listeners did not become ready; preserve the database backup and inspect service logs." >&2
        exit 1
    fi
    sleep 2
    attempt=$((attempt + 1))
done

echo "Compose release is running. Public app: 127.0.0.1:8080; private app: 127.0.0.1:8081."
echo "Pre-release database backup: $backup (owner-only permissions)."
compose ps
