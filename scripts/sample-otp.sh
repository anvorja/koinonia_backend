#!/usr/bin/env bash
# Prints the current second factor code of the sample users (pastor, secretaria, proteccion, admin, superadmin).
# With --setup it prints the key to add them to an authenticator app.
set -euo pipefail
cd "$(dirname "$0")/.."
SAMPLE_OTP_SECRET=$(grep '^SAMPLE_OTP_SECRET=' .env | cut -d= -f2-) MODE=${1:-} python3 - <<'PY'
import base64, hashlib, hmac, os, struct, time

secret = os.environ["SAMPLE_OTP_SECRET"].encode()
if os.environ["MODE"] == "--setup":
    print("Clave para la app de autenticación:", base64.b32encode(secret).decode().rstrip("="))
else:
    now = int(time.time())
    digest = hmac.new(secret, struct.pack(">Q", now // 30), hashlib.sha1).digest()
    start = digest[-1] & 15
    code = (struct.unpack(">I", digest[start:start + 4])[0] & 0x7FFFFFFF) % 10**6
    print(f"{code:06d} (sirve {30 - now % 30} s más)")
PY
