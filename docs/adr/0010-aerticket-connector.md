# 0010. AerTicket, the first real supplier, and what it changed in the connector contract

Date: 2026-12-14 · Status: Accepted

## Context

AerTicket (India) is the first real flights supplier, ahead of TripJack. Its API (documented as the Elkanio consolidated API) differs from our mocks in ways every aggregator shares:

- **Sessions.** A search opens a 15-minute session; fares, pricing and booking only work inside it.
- **Polled search.** Results arrive over several polls until `is_complete`.
- **Fare families on demand.** Search gives one price per flight; its fare families need a call per flight.
- **Asynchronous ticketing.** Booking is create, then purchase (from a prepaid AerTicket wallet), then poll. The airline may answer later than any HTTP call should wait ("soft failure" or still in progress), or pause to report a fare or schedule change ("book break").
- **Booking requirements vary per fare**: title and gender, nationality (MHA rule for foreign nationals on domestic flights), and sometimes passport, PAN, GST or eligibility documents.
- **No lookup by our key.** AerTicket rejects a second booking of the same passenger on the same flight, so a blind retry fails instead of finding the first booking.

## Decision

**Contract** (`connector-kit`, `travel-model`):
- `SupplierBooking` gains `PENDING`: the supplier has the booking (under `supplierRef`) but the airline has not ticketed it. Nothing may be undone then. `SupplierConnector.checkBooking(supplierRef)` asks again. Connectors that never answer PENDING need not implement it.
- `IdempotencyStore`: durable key → supplier reference memory for connectors whose supplier cannot look a booking up by our key. The gateway backs it with a table (`supply.supplier_booking_keys`), so retries on any instance find the first booking.
- `Traveller` gains optional `gender` (asked only when the title does not imply one) and `nationality`. The customer app now requires a title and a nationality (default Indian).

**Saga** (`booking`): the ticket step may answer pending. The saga then checks back with growing pauses (20 s doubling to 10 min, configurable first pause), undoing nothing meanwhile. Confirmed continues as before; refused is undone as before; still unsettled after 24 hours is handed to operations (`booking.needs_attention` event) with points and payment still held. New step `TICKET_PENDING` tells the customer the airline is slow.

**Connector** (`connectors/suppliers/aerticket`):
- One AerTicket search per fare type sold (configurable; PUBLISHED by default), polled until complete or the deadline, answering with what arrived.
- Offer ids carry the session, segment, chosen fare, last quoted net price and the flight designators, packed to about 110 characters. Re-pricing an expired session searches again and finds the same flights.
- Search shows the lowest price per flight ("Lowest fare"); re-pricing fetches the real fare family.
- Net price is AerTicket's offered fare (published less the discount it passes on); the SRP adds the bank's margin on top.
- Booking re-prices in the session, refuses if the price rose since the customer's quote, checks AerTicket's requirements up front (refusing what we cannot collect yet rather than failing after payment), creates the booking, pays from the wallet and polls within the gateway's 30-second booking budget. A book break is accepted only if nothing the customer would care about changed (fare same or lower, same times and bags); otherwise declined.
- Cancel asks for charges first (AerTicket requires it), cancels each ticketed passenger once, releases holds, and refuses while the airline is still ticketing (the saga retries).
- Wallet too low is a supplier-unavailable error (an operations problem), not a customer rejection.
- AerTicket times have no UTC offset; zones come from the airport's country (or airport, for multi-zone countries). Flights we cannot place are skipped, never shown with a wrong time.

**Deployment**: off unless `AERTICKET_ENABLED=true` with a refresh token; then each bank switches it on in the console. Tests run against an in-process stand-in that follows the documented behaviour; `AerTicketSandboxTest` runs the certification suite against AerTicket's dev environment once credentials exist.

## Consequences

- TripJack and later aggregators reuse PENDING, `checkBooking`, the idempotency store and the traveller fields.
- Not supported yet, and refused with a clear reason: passport, PAN, GST or eligibility-document fares, mandatory seats or meals, international bookings needing passports, foreign nationals on domestic flights. Hotels and insurance (also in AerTicket's API) are not built.
- The gateway's 3-second search budget may be short for a real aggregator; the sandbox run will tell us, and the budget is configuration.
- Customer-facing confirmation of a mid-booking price change, ancillaries, holds and reissue are follow-ups.
- Until operations tooling exists, `booking.needs_attention` events must be watched by hand.
