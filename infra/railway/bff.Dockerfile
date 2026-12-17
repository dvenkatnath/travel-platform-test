# Railway: the customer or console BFF, picked by the service's APP variable (customer-bff or console-bff).
FROM node:22-slim AS build
ARG APP
RUN corepack enable
WORKDIR /src
COPY . .
RUN test -n "$APP" || (echo "Set the APP variable" && exit 1); \
    pnpm install --frozen-lockfile --filter "@tp/${APP}..." \
 && pnpm --filter "@tp/${APP}" deploy --prod --legacy /out

FROM node:22-slim
WORKDIR /app
COPY --from=build /out /app
USER node
ENV NODE_ENV=production
CMD ["node", "src/main.ts"]
