# syntax=docker/dockerfile:1.7
# Builds the two web apps and packages the two BFFs. Build from the repo root.
# The public addresses are baked into the web apps: the console frames the customer app for its
# live preview, and the customer app only accepts preview drafts from the console's origin.

FROM node:22-slim AS build
RUN corepack enable
WORKDIR /src
COPY . .
ARG PUBLIC_CUSTOMER_URL
ARG PUBLIC_CONSOLE_URL
RUN --mount=type=cache,target=/root/.local/share/pnpm/store \
    pnpm install --frozen-lockfile \
 && VITE_CONSOLE_ORIGINS="${PUBLIC_CONSOLE_URL}" pnpm --filter @tp/customer-web build \
 && VITE_CUSTOMER_APP_URL="${PUBLIC_CUSTOMER_URL}" pnpm --filter @tp/console-web build \
 && pnpm --filter @tp/customer-bff deploy --prod --legacy /out/customer-bff \
 && pnpm --filter @tp/console-bff deploy --prod --legacy /out/console-bff

FROM node:22-slim AS bff-runtime
WORKDIR /app
USER node
ENV NODE_ENV=production
CMD ["node", "src/main.ts"]

FROM bff-runtime AS customer-bff
COPY --from=build /out/customer-bff /app

FROM bff-runtime AS console-bff
COPY --from=build /out/console-bff /app

# Front door: serves both web apps, proxies their APIs, terminates HTTPS when a domain is set.
FROM caddy:2 AS web
COPY --from=build /src/apps/customer-web/dist /srv/customer
COPY --from=build /src/apps/console-web/dist /srv/console
COPY infra/server/Caddyfile /etc/caddy/Caddyfile
