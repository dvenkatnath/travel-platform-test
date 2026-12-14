# Architecture decision records

One file per decision, numbered, never edited after acceptance (supersede with a new ADR instead).

| # | Decision | Status |
| --- | --- | --- |
| [0001](0001-monorepo-build-tooling.md) | Monorepo with Gradle for Java and pnpm for TypeScript | Accepted |
| [0002](0002-tenant-database-routing.md) | Route every request to the bank's own database, fail closed | Accepted |
| [0003](0003-canonical-travel-model.md) | One canonical travel model that all suppliers map into | Accepted |
| [0004](0004-tenant-experience-config.md) | Server-driven bank experience: theme, branding, versioned widget layouts | Accepted |
| [0005](0005-supplier-connector-framework.md) | Supplier connectors as certified plug-ins behind one gateway | Accepted |
| [0006](0006-srp-decision-engine.md) | SRP decision engine: one pure pipeline per bank policy | Accepted |
| [0007](0007-customer-app-and-bff.md) | Customer app: themed tokens, server-driven widgets, thin BFF owning the session | Accepted |
| [0008](0008-booking-saga.md) | Booking saga on Temporal, with personal data kept in the bank database | Accepted |
| [0009](0009-bank-console.md) | Bank console: staff scoped to one bank, roles, audit, live preview through the real customer app | Accepted |
| [0010](0010-aerticket-connector.md) | AerTicket connector; pending bookings, idempotency store and traveller fields in the contract | Accepted |
