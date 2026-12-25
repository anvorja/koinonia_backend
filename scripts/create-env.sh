#!/usr/bin/env bash
# Creates .env with random local passwords. It never overwrites an existing file.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -e .env ]; then echo ".env ya existe; no se modifica."; exit 0; fi
umask 077
while IFS= read -r line; do
  if [[ "$line" == *"=<generated>" ]]; then
    echo "${line%%=*}=$(openssl rand -hex 12)"
  else
    echo "$line"
  fi
done < .env.example > .env
echo ".env creado. Las claves de los usuarios de ejemplo están en SAMPLE_USERS_PASSWORD y SAMPLE_ADMIN_PASSWORD."
