#!/usr/bin/env bash
# Creates the whole travel platform demo in the Railway project this folder is linked to, from the
# code in this folder (no GitHub link needed). Run from the repo root, once:
#
#   npm i -g @railway/cli        # or: brew install railway
#   railway login
#   railway link                 # pick the project and the production environment
#   ./infra/railway/deploy.sh
#
# To ship later code changes to one service: railway up --service <name> --detach
# What it creates (14 services, all on Railway's private network; only "web" is public):
#   control-plane-db, aurora-db, meridian-db, saffron-db   Postgres 17, each with a volume
#   temporal                                              booking workflow engine, with a volume
#   tenant-config supplier-gateway srp-decision payments loyalty booking   Java services
#   customer-bff console-bff                              Node backends
#   web, console                                          Caddy front doors (customer app, bank console), behind a demo password
set -euo pipefail
cd "$(dirname "$0")/../.."
command -v railway >/dev/null || { echo "Install the Railway CLI first: npm i -g @railway/cli" >&2; exit 1; }
railway status >/dev/null || { echo "Run 'railway login' and 'railway link' first." >&2; exit 1; }

command -v htpasswd >/dev/null || { echo "htpasswd is missing (it comes with macOS; on Linux: apt-get install apache2-utils)." >&2; exit 1; }
secret() { openssl rand -hex 32; }
CONTROL_PLANE_DB_PASSWORD=$(secret)
AURORA_DB_PASSWORD=$(secret); MERIDIAN_DB_PASSWORD=$(secret); SAFFRON_DB_PASSWORD=$(secret)
DEMO_PASSWORD=${DEMO_PASSWORD:-$(openssl rand -hex 8)}
DEMO_PASSWORD_HASH=$(htpasswd -bnBC 10 "" "$DEMO_PASSWORD" | tr -d ':\n')

INT=railway.internal
DF=infra/railway

add() { # add <service> KEY=VALUE...
  local name=$1; shift
  local args=()
  for kv in "$@"; do args+=(--variables "$kv"); done
  echo "== creating $name"
  railway add --service "$name" "${args[@]}"
}
volume() { railway volume --service "$1" add --mount-path "$2"; }
deploy() { echo "== uploading $1"; railway up --service "$1" --detach; }

# Databases and workflow engine
add control-plane-db RAILWAY_DOCKERFILE_PATH=$DF/control-db.Dockerfile \
  POSTGRES_DB=control_plane POSTGRES_USER=travel POSTGRES_PASSWORD=$CONTROL_PLANE_DB_PASSWORD
volume control-plane-db /var/lib/postgresql/data
deploy control-plane-db

for bank in aurora meridian saffron; do
  pw_var="$(echo "$bank" | tr a-z A-Z)_DB_PASSWORD"
  add "$bank-db" RAILWAY_DOCKERFILE_PATH=$DF/bank-db.Dockerfile \
    POSTGRES_DB=travel POSTGRES_USER=travel "POSTGRES_PASSWORD=${!pw_var}" TP_TENANT_ID=$bank
  volume "$bank-db" /var/lib/postgresql/data
  deploy "$bank-db"
done

add temporal RAILWAY_DOCKERFILE_PATH=$DF/temporal.Dockerfile RAILWAY_RUN_UID=0
volume temporal /home/temporal/data
deploy temporal

# Java services
JAVA_COMMON=(
  RAILWAY_DOCKERFILE_PATH=$DF/java.Dockerfile
  CONTROL_PLANE_DB_URL=jdbc:postgresql://control-plane-db.$INT:5432/control_plane
  CONTROL_PLANE_DB_USER=travel
  CONTROL_PLANE_DB_PASSWORD=$CONTROL_PLANE_DB_PASSWORD
  SUPPLIER_GATEWAY_URL=http://supplier-gateway.$INT:8082
  SRP_URL=http://srp-decision.$INT:8083
  PAYMENTS_URL=http://payments.$INT:8085
  LOYALTY_URL=http://loyalty.$INT:8086
)
java_service() { add "$1" "${JAVA_COMMON[@]}" SERVICE=$1 PORT=$2 "${@:3}"; deploy "$1"; }
java_service tenant-config 8081
java_service supplier-gateway 8082
java_service srp-decision 8083
java_service payments 8085
java_service loyalty 8086
java_service booking 8084 \
  TEMPORAL_MODE=server TEMPORAL_TARGET=temporal.$INT:7233 \
  SPRING_CONFIG_ADDITIONALLOCATION=file:/config/tenants.yaml \
  AURORA_DB_HOST=aurora-db.$INT MERIDIAN_DB_HOST=meridian-db.$INT SAFFRON_DB_HOST=saffron-db.$INT \
  AURORA_DB_PASSWORD=$AURORA_DB_PASSWORD MERIDIAN_DB_PASSWORD=$MERIDIAN_DB_PASSWORD SAFFRON_DB_PASSWORD=$SAFFRON_DB_PASSWORD

# Node backends
add customer-bff RAILWAY_DOCKERFILE_PATH=$DF/bff.Dockerfile APP=customer-bff HOST=:: PORT=8090 MOCK_IDP=true \
  TENANT_CONFIG_URL=http://tenant-config.$INT:8081 SRP_URL=http://srp-decision.$INT:8083 \
  BOOKING_URL=http://booking.$INT:8084 LOYALTY_URL=http://loyalty.$INT:8086 \
  SESSION_SECRET=$(secret) AURORA_SSO_SECRET=$(secret) MERIDIAN_SSO_SECRET=$(secret) SAFFRON_SSO_SECRET=$(secret)
deploy customer-bff
add console-bff RAILWAY_DOCKERFILE_PATH=$DF/bff.Dockerfile APP=console-bff HOST=:: PORT=8091 MOCK_IDP=true \
  TENANT_CONFIG_URL=http://tenant-config.$INT:8081 SRP_URL=http://srp-decision.$INT:8083 \
  SUPPLIER_GATEWAY_URL=http://supplier-gateway.$INT:8082 SESSION_SECRET=$(secret)
deploy console-bff

# Public front door. The same Caddy image runs twice, so each part gets its own Railway domain:
# "web" exposes the customer app (port 80), "console" exposes the bank console (port 8081).
WEB_VARS=(RAILWAY_DOCKERFILE_PATH=$DF/web.Dockerfile CUSTOMER_SITE=:80 CONSOLE_SITE=:8081
  CUSTOMER_BFF_UPSTREAM=customer-bff.$INT:8090 CONSOLE_BFF_UPSTREAM=console-bff.$INT:8091
  DEMO_USER=demo "DEMO_PASSWORD_HASH=$DEMO_PASSWORD_HASH")
add web "${WEB_VARS[@]}"
add console "${WEB_VARS[@]}"
domain_of() { railway domain --service "$1" --port "$2" 2>&1 | grep -oE '[a-z0-9.-]+\.up\.railway\.app' | head -n 1; }
CUSTOMER_DOMAIN=$(domain_of web 80)
CONSOLE_DOMAIN=$(domain_of console 8081)
[ -n "$CUSTOMER_DOMAIN" ] && [ -n "$CONSOLE_DOMAIN" ] || { echo "Could not create the public domains; check 'railway domain list --service web' and '--service console'." >&2; exit 1; }
for s in web console; do
  railway variable set --service "$s" --skip-deploys \
    "PUBLIC_CUSTOMER_URL=https://$CUSTOMER_DOMAIN" "PUBLIC_CONSOLE_URL=https://$CONSOLE_DOMAIN"
  deploy "$s"
done

cat <<MSG

Done. Builds now run on Railway (Java services take several minutes; booking may restart a few
times until the databases and Temporal are up). Watch them in the Railway dashboard, or: railway service status --service booking

  Customer app:  https://$CUSTOMER_DOMAIN/sso/mock/login?bank=aurora&persona=asha
  Bank console:  https://$CONSOLE_DOMAIN/auth/mock/login?bank=aurora&staff=priya
  Demo login:    demo / $DEMO_PASSWORD   (note it down: it is not stored anywhere else)
MSG
