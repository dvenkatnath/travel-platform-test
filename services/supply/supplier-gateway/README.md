# supplier-gateway

One flight search across every supplier a bank has switched on. See [ADR 0005](../../../docs/adr/0005-supplier-connector-framework.md).

```bash
make up
./gradlew :supplier-gateway:bootRun      # http://localhost:8082
curl -s -X POST localhost:8082/api/v1/flights/search -H 'X-Tenant-Id: aurora' \
  -H 'Content-Type: application/json' \
  -d '{"origin":"DEL","destination":"BOM","departureDate":"2027-01-15","adults":1}'
```

| Method and path | Use |
| --- | --- |
| `POST /api/v1/flights/search` | Net offers from all enabled suppliers, cheapest first, with each supplier's outcome |
| `POST /api/v1/flights/reprice` | One supplier's current price for an offer (410 when gone) |
| `POST /api/v1/flights/book` | Book with one supplier, idempotent on `idempotencyKey`; a rejection is `200` with `status: REJECTED` |
| `POST /api/v1/flights/cancel` | Cancel a booking (the saga's undo); works even if the bank has since switched the supplier off |
| `GET /api/v1/suppliers` | Deployed connectors, their fare types and circuit state |
| `GET /api/v1/tenants/{id}/suppliers` | Which suppliers a bank has on |
| `PUT /api/v1/tenants/{id}/suppliers/{supplier}` | `{"enabled":false}` switches a supplier off for that bank from the next search |

Demo mix: Aurora has all three mock suppliers, Meridian has Skyline and AirHub, Saffron has AirHub and FareBox.
