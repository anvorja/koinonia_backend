#!/usr/bin/env bash
# Starts PostgreSQL and Keycloak, waits for them and runs the backend on port 8080.
set -euo pipefail
cd "$(dirname "$0")/.."
./scripts/create-env.sh
docker compose up -d --wait database
docker compose up -d identity-proxy mail
set -a; . ./.env; set +a
echo "Esperando a Keycloak…"
for _ in $(seq 60); do
  curl -fsS "$IDENTITY_ISSUER_URI/.well-known/openid-configuration" >/dev/null 2>&1 && break
  sleep 2
done
exec ./gradlew :app-service:bootRun
