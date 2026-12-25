#!/usr/bin/env bash
# Creates .env with random local passwords. It never changes a value that already exists.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
if [ -e .env ]; then
  # Values already chosen stay; only variables added later are missing.
  if ! grep -q '^SAMPLE_OTP_SECRET=' .env; then
    echo "SAMPLE_OTP_SECRET=$(openssl rand -hex 12)" >> .env
    echo ".env ya existía; se agregó SAMPLE_OTP_SECRET."
  fi
  exit 0
fi
while IFS= read -r line; do
  if [[ "$line" == *"=<generated>" ]]; then
    echo "${line%%=*}=$(openssl rand -hex 12)"
  else
    echo "$line"
  fi
done < .env.example > .env
echo ".env creado. Las claves de los usuarios de ejemplo están en SAMPLE_USERS_PASSWORD y SAMPLE_ADMIN_PASSWORD."
