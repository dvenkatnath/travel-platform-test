# 0003. One canonical travel model that all suppliers map into

Date: 2026-12-13 · Status: Accepted

## Context

Suppliers (TripJack first, more aggregators later) each have their own API shapes. The BRD asks that suppliers can be added in 2 to 3 weeks and switched off in minutes, and that the SRP intelligence layer compares fares across suppliers.

## Decision

`libs/java/travel-model` defines the canonical types: `FlightSearchRequest`, `Itinerary`, `FlightSegment`, `FareOffer`, `FareBreakdown`, `Money`, `FareType` and friends. They are plain, immutable Java records with validation and no framework dependencies.

- Connectors translate their supplier's API into these types and back; nothing past a connector sees supplier formats.
- `Itinerary.journeyKey()` identifies the same flights sold by different suppliers, so search can de-duplicate and the SRP can choose the best source.
- `FareBreakdown.netTotal()` is our cost. Markups, promotions and points pricing are applied later by the SRP and pricing layers, never stored in the supplier offer.
- `Money` always holds minor-unit scale and refuses mixed currencies.
- `libs/ts/travel-model` mirrors these types for BFFs and front ends (money as a decimal string).

## Consequences

- Adding a supplier is a mapping job, tested by the connector certification suite (M2).
- Changing the model touches every connector, so fields are added, not changed; removals go through a deprecation cycle.
