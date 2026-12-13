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
