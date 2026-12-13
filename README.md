# Travel Platform

White-label travel booking embedded inside Indian banking apps (B2B2C). A bank's customers search and book flights (and later hotels and more) from within the bank's own app, paying with cards, UPI or loyalty points, under the bank's branding.

> **Status:** Milestone M6 (bank consoles). See the build milestone plan for what comes next.

## What makes it different

- **White-label per bank:** 3 distinct themes (Classic, Premium, Vivid), bank colours, logo, fonts and points name, plus a widget-based home layout composed per bank.
- **SRP intelligence layer:** decides what the search results page serves: cheapest fare across suppliers, customer-type fares, margin optimisation and promotions.
- **Plug-in suppliers:** a connector framework to add or remove supplier/aggregator APIs quickly. First supplier: **TripJack**.
- **Bank integrations:** SSO hand-off from the bank app and loyalty (LMS) integration for points balance, burn and earn.

## Architecture at a glance

- **Monorepo**, microservices grouped in 7 domains: Edge, Platform, Discovery, Transaction, Supply, Engagement, Insight.
- **Java 21 / Spring Boot** core services, **TypeScript** BFFs, **React** front ends.
- **Multi-tenant:** one shared codebase and shared services; **every bank on its own physically separate database** (dedicated PostgreSQL per bank). A shared control-plane DB holds only non-personal config.
- **Booking** as an orchestrated saga (Temporal) with a transactional outbox.
- **Hosting:** AWS Mumbai, with Hyderabad for DR.

## Repository layout

```
apps/            React front ends (customer-web, console-web)
bff/             TypeScript backends-for-frontends
services/        Java/Spring Boot microservices, by domain
connectors/      Plug-ins: suppliers (mock, TripJack next), loyalty (mock LMS), payments (mock gateway)
libs/            Shared libraries (java, ts)
infra/           Terraform and Kubernetes
docs/adr/        Architecture decision records
tools/           Dev and build tooling
```

## Getting started

Prerequisites: Java 21, Node 22 with pnpm 10, Docker.

```bash
make up        # control-plane DB + one Postgres per demo bank (Aurora, Meridian, Saffron) + Redis + Temporal
make build     # Gradle build and tests, pnpm install and typecheck
make down      # stop the stack (make reset also deletes its data)
```

| What | Where |
| --- | --- |
| Tenant context and per-bank DB routing | `libs/java/tenancy` ([ADR 0002](docs/adr/0002-tenant-database-routing.md)) |
| Canonical travel model | `libs/java/travel-model`, `libs/ts/travel-model` ([ADR 0003](docs/adr/0003-canonical-travel-model.md)) |
| Build conventions | `build-logic/`, `gradle/libs.versions.toml` ([ADR 0001](docs/adr/0001-monorepo-build-tooling.md)) |
| Tenant config service (themes, branding, layouts) | `services/platform/tenant-config` ([ADR 0004](docs/adr/0004-tenant-experience-config.md)) |
| Supplier connector contract and certification suite | `libs/java/connector-kit`, `libs/java/connector-certification` ([ADR 0005](docs/adr/0005-supplier-connector-framework.md)) |
| Mock suppliers (TripJack next) | `connectors/suppliers/` |
| Supplier gateway (parallel search, on/off per bank) | `services/supply/supplier-gateway` |
| SRP decision engine (what each bank's results page shows) | `services/discovery/srp-decision` ([ADR 0006](docs/adr/0006-srp-decision-engine.md)) |
| Customer BFF (bank SSO hand-off, session, API for the app) | `bff/customer-bff` ([ADR 0007](docs/adr/0007-customer-app-and-bff.md)) |
| Customer web app (three themes, widget home, results, fares) | `apps/customer-web` ([ADR 0007](docs/adr/0007-customer-app-and-bff.md)) |
| Booking saga (price check, points, payment, ticket, undo) | `services/transaction/booking` ([ADR 0008](docs/adr/0008-booking-saga.md)) |
| Payments over each bank's gateway (mock gateway for demos) | `services/transaction/payments`, `libs/java/payments-kit`, `connectors/payments/mock-psp` |
| Loyalty over each bank's LMS (mock LMS for demos) | `services/engagement/loyalty`, `libs/java/loyalty-kit`, `connectors/loyalty/mock-lms` |
| Console BFF (bank staff sign-in, roles, audit trail) | `bff/console-bff` ([ADR 0009](docs/adr/0009-bank-console.md)) |
| Bank console (branding with live preview, home layout, search rules with simulation, suppliers) | `apps/console-web` ([ADR 0009](docs/adr/0009-bank-console.md)) |
| Per-bank schema migrations | `libs/java/tenancy` (`TenantMigrations`) |
| Local stack | `infra/local/` |
| Whole demo on one server (Docker Compose, HTTPS, deployment guide) | `infra/server/` ([guide](infra/server/README.md)) |

Demo banks are fictional: **Aurora Bank**, **Meridian Bank**, **Saffron Finance**. Never use real bank brands in demos.
