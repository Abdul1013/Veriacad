#!/bin/sh
# Run the release database contract in a throwaway PostgreSQL 16 container.
set -eu
name="credential-contract-$$"
DATABASE_PASSWORD=$(openssl rand -hex 24)
export DATABASE_PASSWORD
export POSTGRES_PASSWORD="$DATABASE_PASSWORD"
docker run -d --rm --name "$name" -p 127.0.0.1::5432 -e POSTGRES_PASSWORD -e POSTGRES_DB=credential_acceptance postgres:16-alpine >/dev/null
trap 'docker stop "$name" >/dev/null' EXIT
until docker exec "$name" pg_isready -h localhost -U postgres >/dev/null 2>&1; do sleep 1; done
port=$(docker port "$name" 5432/tcp | cut -d: -f2)
export DATABASE_URL="jdbc:postgresql://127.0.0.1:$port/credential_acceptance" DATABASE_USER=postgres
mvn -B test "$@"
