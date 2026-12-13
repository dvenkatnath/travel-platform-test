# booking

Runs each booking as a saga on Temporal: check price, hold points, authorise payment, ticket with the airline, then capture and commit, undoing earlier steps if anything fails first. Bookings live in each bank's own database. See [ADR 0008](../../../docs/adr/0008-booking-saga.md).

```bash
make up                                   # includes a Temporal dev server (UI on :8233)
./gradlew :booking:bootRun                # http://localhost:8084
TEMPORAL_MODE=embedded ./gradlew :booking:bootRun   # without Docker: Temporal in-process
```

Needs `srp-decision` (:8083), `supplier-gateway` (:8082), `payments` (:8085) and `loyalty` (:8086).

| Method and path | Use |
| --- | --- |
| `POST /api/v1/bookings` | Start a booking (202 with id; status `PENDING`) |
| `GET /api/v1/bookings/{id}?customerRef=` | The customer's own booking: step, status, PNR or failure |
| `GET /api/v1/customers/{ref}/bookings` | A customer's bookings, newest first |

All calls need `X-Tenant-Id`. Demo triggers: card token `tok_visa_0002_declined` or UPI id `fail@upi` decline; traveller surname `Soldout` makes the airline reject.

## Round trips

A round trip is one booking with two legs, paid for in one payment. The request adds
`returnOfferRef`, `returnSearch` (the outbound route reversed, on or after the outbound date, same
travellers) and `returnExpectedPrice`. The saga prices both legs, holds points and authorises the
payment against the total, then tickets the outbound flight and the return flight (idempotency keys
`:ticket` and `:ticket-return`). If the return is refused, the undo cancels the outbound ticket too,
so a customer never ends up with half a trip. The view's `price` is the whole trip;
`outboundPrice` and `returnLeg.price` are the legs. Migration `V2__return_leg.sql`.
