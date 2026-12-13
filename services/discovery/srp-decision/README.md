# srp-decision

Decides what each bank's customers see on the results page. See [ADR 0006](../../../docs/adr/0006-srp-decision-engine.md).

```bash
make up
./gradlew :supplier-gateway:bootRun &     # :8082
./gradlew :srp-decision:bootRun           # :8083
curl -s -X POST localhost:8083/api/v1/flights/results -H 'X-Tenant-Id: aurora' -H 'Content-Type: application/json' \
  -d '{"search":{"origin":"DEL","destination":"BOM","departureDate":"2027-01-15","adults":1},
       "customer":{"segment":"STANDARD","eligibleFareTypes":["STUDENT"]},"sort":"RECOMMENDED"}'
```

| Method and path | Use |
| --- | --- |
| `POST /api/v1/flights/results` | Ranked journeys with fare choices, sort-tab values and the explained top pick |
| `POST /api/v1/flights/quote` | Checkout price for one chosen fare (`offerRef`): re-priced by its supplier, priced by the same policy as results; 410 when gone, 403 when the customer may not buy it |
| `GET` / `PUT /api/v1/tenants/{id}/srp/policy` | Read or replace a bank's policy |
| `POST /api/v1/tenants/{id}/srp/simulate` | Compare a draft policy with the live one on the same search |

Demo policies: Aurora is Balanced with a bank-funded ₹300 card offer, Meridian is Customer first with a bank-funded ₹750 card offer and no markup for private-banking customers, Saffron is Margin first with a platform-funded festive sale.
