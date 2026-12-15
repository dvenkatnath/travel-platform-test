# console-bff

Backend for the bank console ([ADR 0009](../../docs/adr/0009-bank-console.md)). Signs bank staff in, scopes them to their own bank, checks their role, audits every change, and calls the platform services for them.

```bash
pnpm --filter @tp/console-bff start   # :8091
pnpm --filter @tp/console-bff test
```

| Route | Role to change | What |
| --- | --- | --- |
| `GET /auth/mock/staff`, `GET /auth/mock/login?bank=&staff=` | | Demo only (`MOCK_IDP=true`): fictional staff per demo bank, sign in as one |
| `GET /api/me`, `POST /api/logout` | | Who is signed in, for which bank, with which roles |
| `GET /api/audit` | | Recent changes at this bank, newest first |
| `GET /api/experience`, `GET`/`PUT /api/branding`, `PUT /api/theme` | branding | Theme, colours, fonts, logo, points name (tenant config service) |
| `GET`/`POST /api/layouts`, `POST /api/layouts/:version/activate` | branding | Home layout versions: publish, save draft, make an older one live |
| `GET`/`PUT /api/srp/policy`, `POST /api/srp/simulate` | rules | Search results policy and side-by-side simulation (simulation needs the role too, as it shows margins) |
| `GET /api/suppliers`, `PUT /api/suppliers/:id` | suppliers | Suppliers for this bank with health, and on/off |

Demo staff: Aurora Bank `priya` (admin) and `rahul` (marketing: branding only); Meridian Bank `neha` (admin) and `karan` (revenue: rules and suppliers); Saffron Finance `farah` (admin) and `dev` (read only).

Writes need the header `x-tp-console: 1`. Environment: `PORT`, `TENANT_CONFIG_URL`, `SRP_URL`, `SUPPLIER_GATEWAY_URL`, `SESSION_SECRET`, `APP_URL`, `MOCK_IDP`. Local defaults are for development only.

## Platform team: all banks

Platform operators (our own operations team; demo: Arun Verma at `/auth/mock/platform-login?staff=arun`)
sign in without a bank. `GET /api/platform/tenants` lists every bank with its theme, points style,
layout version, suppliers on, search strategy and last console change. `POST /api/platform/enter`
`{ "tenant": "meridian" }` re-issues the session for that bank (it must exist in tenant config) and
writes `platform.enter` to that bank's audit trail; `POST /api/platform/exit` goes back to all banks.
Inside a bank, the operator uses the same pages and rules as bank staff, and every change shows in
the bank's Recent changes as "Name (platform team)". Bank staff get 403 on all platform routes;
bank pages answer 409 until an operator has chosen a bank.
