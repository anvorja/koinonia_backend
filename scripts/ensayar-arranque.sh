#!/usr/bin/env bash
# Arranca Koinonía sobre la última copia de ../respaldos, en una red sin internet, y lo destruye todo al final. Solo
# muestra cantidades. Necesita la clave de las copias y las imágenes postgres:17, Keycloak y koinonia-backend:ci.
set -uo pipefail
cd "$(dirname "$0")/.."
N=ensayo-koinonia; COPIA=$(ls -t ../respaldos/koinonia2*.dump.gpg | head -1); T0=$(date +%s)
limpiar(){ docker rm -fv $N-api $N-db $N-id >/dev/null 2>&1; docker network rm $N >/dev/null 2>&1; rm -f "$E"; echo "quedan del ensayo: $(docker ps -aq --filter name=$N | wc -l)"; }
E=$(mktemp); chmod 600 "$E"; trap limpiar EXIT
echo "copia: $(basename "$COPIA")"
./gradlew -q :app-service:bootJar -x test || exit 1
JAR=$(ls $PWD/applications/app-service/build/libs/koinonia_backend.jar)
docker network create --internal $N >/dev/null || exit 1
P=$(openssl rand -hex 16); W=$(openssl rand -hex 16)
docker run -d --pull never --name $N-db --network $N --network-alias db --tmpfs /var/lib/postgresql/data -e POSTGRES_USER=koinonia -e POSTGRES_DB=koinonia -e POSTGRES_PASSWORD=$P postgres:17 >/dev/null
docker run -d --pull never --name $N-id --network $N --network-alias identidad -e KC_HOSTNAME=http://identidad:8080 -e WEB_CLIENT_SECRET=$W -e ACCOUNTS_CLIENT_SECRET=$W -e SAMPLE_USERS_PASSWORD=$P -e SAMPLE_ADMIN_PASSWORD=$P -e SAMPLE_OTP_SECRET=ensayoensayoensayo22 -v $PWD/deployment/local/keycloak:/opt/keycloak/data/import:ro quay.io/keycloak/keycloak:26.8.4 start-dev --import-realm >/dev/null
q(){ docker exec $N-db psql -U koinonia -d koinonia -Atc "$1"; }
for _ in $(seq 40); do docker exec $N-db pg_isready -q -h 127.0.0.1 -U koinonia && break; sleep 1; done
gpg --batch --quiet --pinentry-mode loopback --passphrase-file ~/koinonia-firma/clave-respaldos.txt --decrypt "$COPIA" | docker exec -i $N-db pg_restore -U koinonia -d koinonia --no-owner --no-privileges 2>&1 | grep -iE "error" | cut -c1-160 | head -5
echo "restaurada en $(( $(date +%s)-T0 )) s; migración de la copia: $(q "select max(version::int) from flyway_schema_history where success")"
C="select (select count(*) from access.account)||' cuentas, '||(select count(*) from people.official_record)||' fichas, '||(select count(*) from privacy.consent_event)||' permisos, '||(select count(*) from events.church_event)||' encuentros'"
echo "antes:   $(q "$C")"
printf '%s\n' DB_URL=jdbc:postgresql://db:5432/koinonia DB_USERNAME=koinonia DB_PASSWORD=$P DB_API_PASSWORD=$W WEB_CLIENT_ID=koinonia-web WEB_CLIENT_SECRET=$W MOBILE_CLIENT_ID=koinonia-mobile WEB_BASE_URL=http://localhost:5173 IDENTITY_PROVIDER=keycloak IDENTITY_ISSUER_URI=http://identidad:8080/realms/koinonia IDENTITY_LOGOUT_URI=http://identidad:8080/salir SUPER_ADMIN_SUBJECTS=0193f000-0000-7000-9000-000000000013 >"$E"
for _ in $(seq 60); do docker logs $N-id 2>&1 | grep -q "Listening on" && break; sleep 1; done
T1=$(date +%s)
docker run -d --pull never --name $N-api --network $N --memory 1200m --env-file "$E" -v $JAR:/k.jar:ro --entrypoint java koinonia-backend:ci -XX:MaxRAMPercentage=75 -jar /k.jar >/dev/null
IP=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' $N-api); U=http://$IP:8080
for _ in $(seq 60); do [ "$(curl -s -m 2 -o /dev/null -w '%{http_code}' $U/actuator/health/readiness)" = 200 ] && LISTA=1 && break; sleep 1; done
echo "aplicación lista: ${LISTA:-NO} en $(( $(date +%s)-T1 )) s; migración final: $(q "select max(version::int) from flyway_schema_history where success")"
for p in events welcome/contents welcome/church privacy/policy supplies/wanted me admin/home-offers; do curl -s -m 10 -o /tmp/r.$$ -w "$p %{http_code} %{size_download} bytes\n" $U/api/v1/$p; done; rm -f /tmp/r.$$
echo "política servida = $(curl -s $U/api/v1/privacy/policy | python3 -c 'import json,sys;print(json.load(sys.stdin).get("version"))') ; en la copia = $(q "select max(version) from privacy.policy")"
echo "después: $(q "$C")"
docker logs $N-api 2>&1 | grep -E " ERROR |Exception" | cut -c1-220 | sort | uniq -c | head -8
[ "${LISTA:-}" ] || docker logs $N-api 2>&1 | tail -15 | cut -c1-300
docker stats --no-stream --format '{{.Name}} {{.MemUsage}}' $N-api
docker exec $N-db psql -U koinonia -d koinonia -c "update privacy.consent_event set granted=granted" 2>&1 | head -1
echo "total $(( $(date +%s)-T0 )) s"
