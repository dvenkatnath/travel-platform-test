# Travel Platform

White-label travel booking embedded inside Indian banking apps (B2B2C). A bank's customers search and book flights (and later hotels and more) from within the bank's own app, paying with cards, UPI or loyalty points, under the bank's branding.

> **Status:** repository scaffold only. Development starts after UI/UX sign-off.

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
connectors/      Supplier connectors (suppliers/tripjack first)
libs/            Shared libraries (java, ts)
infra/           Terraform and Kubernetes
docs/adr/        Architecture decision records
tools/           Dev and build tooling
```
