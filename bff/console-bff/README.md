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
