#!/usr/bin/env bash
# Creates .env with random local passwords. It never changes a value that already exists.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
if [ -e .env ]; then
  # Values already chosen stay; only the variables that were added later are missing.
  while IFS= read -r line; do
    name=${line%%=*}
    if [[ "$line" == [A-Z]*=* ]] && ! grep -q "^$name=" .env; then
      if [[ "$line" == *"=<generated>" ]]; then line="$name=$(openssl rand -hex 12)"; fi
      echo "$line" >> .env
      echo ".env ya existía; se agregó $name."
    fi
  done < .env.example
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
