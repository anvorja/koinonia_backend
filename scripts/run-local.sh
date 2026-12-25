#!/usr/bin/env bash
# Starts PostgreSQL and Keycloak, waits for them and runs the backend on port 8080.
# With --cognito it uses the user pool of AWS instead of Keycloak (koinonia_infra writes .env.cognito).
set -euo pipefail
cd "$(dirname "$0")/.."
./scripts/create-env.sh
docker compose up -d --wait database
if [ "${1:-}" = "--cognito" ]; then
  [ -f .env.cognito ] || { echo "Falta .env.cognito. Créalo con ../koinonia_infra/scripts/levantar-todo.sh" >&2; exit 1; }
  # A session of another AWS account in this terminal must not win over the role of the server.
  unset AWS_PROFILE AWS_ACCESS_KEY_ID AWS_SECRET_ACCESS_KEY AWS_SESSION_TOKEN
  set -a; . ./.env; . ./.env.cognito; set +a
  exec ./gradlew :app-service:bootRun
fi
docker compose up -d identity-proxy mail
set -a; . ./.env; set +a
echo "Esperando a Keycloak…"
for _ in $(seq 60); do
  curl -fsS "$IDENTITY_ISSUER_URI/.well-known/openid-configuration" >/dev/null 2>&1 && break
  sleep 2
done
exec ./gradlew :app-service:bootRun
