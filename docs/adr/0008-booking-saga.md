# 0008. Booking saga on Temporal, with personal data kept in the bank database

Date: 2026-12-13 · Status: Accepted

## Context

A booking touches four systems that can each fail independently: the SRP layer (is the price still right), the bank's loyalty system (points), the bank's payment gateway, and the airline via a supplier. The customer must never pay for a flight they did not get, or lose points on a failed booking. The architecture chose an orchestrated saga on self-hosted Temporal (architecture doc, "Booking"). Banks also require that customer data stays in their own database (ADR 0002).

## Decision

**One workflow per booking** (`services/transaction/booking`, `BookingWorkflowImpl`):

1. Check price: re-price the chosen offer through `srp-decision` (`POST /flights/quote`); stop if the fare is gone or the price differs from what the customer saw.
2. Hold points in the bank's loyalty system (`services/engagement/loyalty`).
3. Authorise the rest on the bank's payment gateway (`services/transaction/payments`).
4. Ticket with the airline through the supplier gateway (`POST /flights/book`). This is the pivot.
5. Capture the payment, commit the points, mark the booking confirmed and write a `booking.confirmed` event to the outbox in the same transaction.

Before the pivot, any failure undoes earlier steps newest first (cancel ticket, void payment, release points) and marks the booking `FAILED` with a code the app explains ("Nothing was charged"). Each undo is registered before its step and does nothing if the step left nothing behind, so a lost answer still gets cleaned up. After the pivot, steps retry for up to a day instead of undoing a real ticket.

**Only ids go through Temporal.** Activities take `(tenant, bookingId)` and read details from the bank's own database, so travellers, contact details and payment tokens never enter Temporal's history, which lives in shared infrastructure. The payment token is deleted from the booking row once authorised or failed.

**Idempotency everywhere.** Downstream calls use the booking id plus the step as the idempotency key (`BK…:points`, `BK…:payment`, `BK…:ticket`), so Temporal's retries never double-book, double-hold or double-charge. Supplier, loyalty and payment kits make idempotency part of their contracts.

**Bookings live per bank.** The booking service has no shared database: `tp.tenancy.migrations` runs its Flyway migrations in every active bank's database at startup (`TenantMigrations` in `libs/java/tenancy`), through the tenant-routing data source, so the ownership marker is checked first.

**Banks' systems behind kits.** `loyalty-kit` and `payments-kit` define the contracts (hold, commit, release; authorise, capture, void) the way `connector-kit` does for suppliers. Demo banks use the in-memory mock LMS and mock gateway, which include test triggers: the card token `tok_visa_0002_declined` and UPI id `fail@upi` decline, and the traveller surname `Soldout` makes the airline reject.

**Temporal modes.** `TEMPORAL_MODE=server` (default) connects to a Temporal cluster (`make up` runs a dev server). `TEMPORAL_MODE=embedded` runs Temporal in-process for tests and laptop demos without Docker; workflows then do not survive a restart.

## Consequences

- The processing screen polls `GET /bookings/{id}` and shows the saga's step; the app never guesses an outcome.
- Holds that are never released (for example if the bank's LMS is down for a day) rely on the LMS expiring them; real LMS adapters must say how long holds live.
- An outbox publisher (to the event bus for notifications, loyalty earn and analytics) is still to come; events accumulate in each bank's `booking.outbox` table until then.
- Refunds and cancellations after ticketing are a separate flow, planned after the demo.
