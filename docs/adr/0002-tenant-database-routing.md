# 0002. Route every request to the bank's own database, fail closed

Date: 2026-12-13 · Status: Accepted

## Context

G decided (2026-12-12) that every bank gets a **physically separate database**, with one shared codebase and shared services. Banks will ask us to prove that their customers' data can never be read through another bank's request.

## Decision

The `libs/java/tenancy` library is the only way a service gets a database connection:

1. The edge gateway derives the tenant from the bank's signed SSO token and sets `X-Tenant-Id`, stripping any client-supplied value. `TenantHeaderFilter` checks the tenant is registered and active, then holds it in `TenantContext` for the request only.
2. `TenantRoutingDataSource` is the service's only `DataSource`. It picks the current tenant's database from the `TenantDirectory` and opens that tenant's pool lazily.
3. It **fails closed**: no tenant, an unknown tenant or a suspended tenant throws. There is no default database.
4. Each bank database holds a `tp_tenant_marker` row naming its owner. A new pool is checked against it before first use, so a misconfigured registry entry cannot point one bank at another bank's data.
5. Work handed to other threads must be wrapped with `TenantContext.propagate`, so a tenant never leaks onto a pooled thread.

Today the directory is read from configuration (`tp.tenancy.tenants.*`). From M1 it is backed by the control-plane tenant registry, and passwords become AWS Secrets Manager references.

## Consequences

- Isolation is tested in `TenantIsolationTest` (cross-bank reads, misconfiguration, 400 concurrent mixed requests) and demoable.
- Every data-owning service must depend on `tenancy`; a service that builds its own `DataSource` breaks the guarantee, which code review must catch.
- Cross-bank reporting (our own analytics) goes through the event pipeline, never through direct queries across tenant databases.
