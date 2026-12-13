# customer-bff

Backend for the customer web app ([ADR 0007](../../docs/adr/0007-customer-app-and-bff.md)). It turns a bank's sign-in hand-off into a session and is the only thing the browser talks to.

```bash
pnpm --filter @tp/customer-bff start   # :8090
pnpm --filter @tp/customer-bff test
```

| Route | What |
| --- | --- |
| `GET /sso/handoff?token=` | Verifies the bank-signed hand-off token with that bank's secret, sets the session cookie, redirects to the app |
| `GET /sso/mock/login?bank=&persona=` | Demo only (`MOCK_IDP=true`): signs a hand-off for a fictional customer, as a bank app would |
| `GET /sso/mock/personas` | Demo only: fictional customers per demo bank |
| `GET /api/session`, `POST /api/session/logout` | Who is signed in |
| `GET /api/experience` | The bank's theme, branding and home layout (tenant config service) |
| `POST /api/flights/results` | Search results from `srp-decision`; tenant and customer segment come from the session, never the request |
| `POST /api/flights/quote` | Checkout price for a chosen fare, without net price, margin or supplier |
| `GET /api/points` | Live points balance from the bank's loyalty system (503 hides the points option) |
| `POST /api/bookings`, `GET /api/bookings/:id`, `GET /api/trips` | Start and follow a booking, and list trips, always as the session's customer |

Environment: `PORT`, `TENANT_CONFIG_URL`, `SRP_URL`, `BOOKING_URL`, `LOYALTY_URL`, `SESSION_SECRET`, `AURORA_SSO_SECRET`, `MERIDIAN_SSO_SECRET`, `SAFFRON_SSO_SECRET`, `APP_URL`, `MOCK_IDP`. Local defaults are for development only; every secret must be set outside it.
