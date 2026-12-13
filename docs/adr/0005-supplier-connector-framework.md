# 0005. Supplier connectors as certified plug-ins behind one gateway

Date: 2026-12-13 · Status: Accepted

## Context

The BRD (module SIF) asks that a supplier or aggregator can be added in 2 to 3 weeks and switched off in minutes, without changes elsewhere. TripJack is the first real supplier; its docs are pending, so the demo runs on mock suppliers until then.

## Decision

- **Contract** (`libs/java/connector-kit`): a connector implements `SupplierConnector` with `searchFlights` and `reprice`, speaking only the canonical model. It gets per-call context (`SupplierCall`: bank, that bank's supplier credentials, deadline, trace id) and reports failures as `SupplierException` with a kind (timeout, unavailable, invalid response).
- **Certification** (`libs/java/connector-certification`): a JUnit suite every connector's tests extend. It checks offers match the request, belong to the supplier, are priced in INR and not expired, only use declared fare types, have unique ids, arrive within budget, and can be re-priced. A connector must pass before it can be enabled.
- **Gateway** (`services/supply/supplier-gateway`): every `SupplierConnector` bean is registered. A search fans out on virtual threads to the suppliers the bank switched on, waits at most the search budget (3 s), and answers with what came back plus a per-supplier outcome. A circuit breaker per supplier (5 failures, 30 s open, one trial call) stops a bad supplier from slowing searches.
- **On/off per bank** is a row in the gateway's own schema (`supply`) of the control-plane database, read on every search, so a switch applies to the next search.
- Gateway offers are **net supplier prices**. Ranking, markup, promotions and fare-type eligibility belong to the SRP layer (M3); the gateway is never called by customers.
- **Mock suppliers** (`connectors/suppliers/mock`) generate deterministic domestic schedules from fictional airlines. All three sell overlapping flights at different prices, one has student, senior and armed-forces fares, one is fast but fails 15% of searches, so the demo shows de-duplication, special fares and resilience.

Control-plane services each own a schema (`tenant_config`, `supply`) with their own Flyway history, so they can share one database without sharing tables.

## Consequences

- Adding TripJack means: a `connectors/suppliers/tripjack` module, its certification test against the sandbox, one bean in the gateway, then switching it on per bank.
- Round trips are searched as two one-way searches until M3 adds them to the search service.
- Per-bank supplier credentials are passed through the contract but not yet stored; they move to Secrets Manager with the first real connector.
