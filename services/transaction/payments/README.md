# payments

Authorise, capture and void over each bank's payment gateway (`PaymentGateway` in `libs/java/payments-kit`), for the booking saga. Card numbers never reach the platform: the gateway's hosted fields return a token, and the kit rejects anything that looks like a card number. Demo banks use the in-memory mock gateway (`connectors/payments/mock-psp`).

| Method and path | Use |
| --- | --- |
| `POST /api/v1/payments/authorize` | Reserve an amount (`amount`, `method {type, token}`, `idempotencyKey`, `reference`) |
| `POST /api/v1/payments/{id}/capture` | Take the money after the airline confirms |
| `POST /api/v1/payments/{id}/void` | Let the authorisation go when the booking is undone |

Test methods: card token `tok_visa_4242` approves, `tok_visa_0002_declined` declines; UPI `fail@upi` declines. Port 8085.
