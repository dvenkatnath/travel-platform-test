# 0006. SRP decision engine: one pure pipeline per bank policy

Date: 2026-12-13 · Status: Accepted

## Context

G asked for an intelligence layer controlling what the search results page (SRP) serves: the lowest fare across suppliers, customer-type fares, margin optimisation and promotions (BRD module SRI, Phase 1 rules-based). Banks will want to try a rule change before customers see it.

## Decision

The `srp-decision` service (Discovery domain) pulls net offers from the supplier gateway and runs a pure, deterministic engine (`SrpEngine`) with five steps:

1. **Eligibility:** special fares (student, senior citizen, armed forces, corporate) only for customers the bank marks eligible at SSO hand-off.
2. **Pricing:** the first matching markup rule (by route, carrier, fare type or customer segment) or the default, capped by a maximum markup percentage; prices rounded up to whole rupees. Then the best live promotion. Bank-funded promotions leave our margin alone; platform-funded ones stop at a margin floor. No stacking.
3. **Cheapest source:** when several suppliers sell the same fare family on the same flights, keep the lowest price (higher margin breaks ties).
4. **Ranking:** journeys scored on price, duration, stops, departure time and margin, weighted by the bank's strategy (Customer first, Balanced, Margin first). The Recommended top pick is never more than a set percentage dearer than the cheapest (default 10%), so ranking cannot push customers to a pricier fare.
5. **Explanation:** badges (Recommended, Cheapest, Fastest, Promo) and up to three plain-language reasons for the top pick.

Each bank's policy is one JSON document in the service's own schema (`srp`). `POST /tenants/{id}/srp/simulate` runs the current and a draft policy on the same offers and returns both, with the margin change and a per-fare decision trace for the console.

Customer responses carry no supplier names, net prices or margins; fares carry an opaque `offerRef` for booking.

## Consequences

- Same inputs give the same page, so simulation predicts production and results are explainable to banks and auditors.
- Phase 2 (A/B tests, learned ranking) can replace the scoring step without touching eligibility, pricing or guardrails.
- Policy history and approval workflow arrive with the console (M6); today a save replaces the policy and bumps its revision.
