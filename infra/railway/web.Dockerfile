# Railway: the front door. Builds both web apps and serves them with Caddy; Railway terminates HTTPS.
# PUBLIC_CUSTOMER_URL and PUBLIC_CONSOLE_URL are the two public Railway domains of this service.
FROM node:22-slim AS build
RUN corepack enable
WORKDIR /src
COPY . .
ARG PUBLIC_CUSTOMER_URL
ARG PUBLIC_CONSOLE_URL
RUN pnpm install --frozen-lockfile --filter "@tp/customer-web..." --filter "@tp/console-web..." \
 && VITE_CONSOLE_ORIGINS="${PUBLIC_CONSOLE_URL}" pnpm --filter @tp/customer-web build \
 && VITE_CUSTOMER_APP_URL="${PUBLIC_CUSTOMER_URL}" pnpm --filter @tp/console-web build

FROM caddy:2
COPY --from=build /src/apps/customer-web/dist /srv/customer
COPY --from=build /src/apps/console-web/dist /srv/console
COPY infra/railway/Caddyfile /etc/caddy/Caddyfile
