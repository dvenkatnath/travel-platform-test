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

## Users and rights

Bank console users live in tenant config (`console_user`, migration V5), not in this BFF. Sign-in
(`/auth/mock/login`) asks tenant config, which refuses disabled users, and the session lasts as long
as the bank's sign-in settings say. Every request re-reads the user's rights, so a right taken away or
a user disabled takes effect on their next click. People with the **users** right manage others at
`/api/users` and `/api/sign-in-policy`; nobody can remove their own users right or disable themselves,
and tenant config keeps at least one active user admin per bank.

Rights: `branding`, `rules`, `suppliers`, `users`, `reports`. A user with none can look but change nothing.

## Supplier reports (demo data)

`GET /api/reports/suppliers?days=7|30|90&product=ALL|FLIGHTS|HOTELS` (reports right) and
`GET /api/platform/reports/suppliers` (platform team, all active banks) return totals with the
change against the previous period, a daily series, a per-supplier scorecard (volume, value, margin,
uptime, latency, errors, confirmation rate and time, price changes at checkout, searches per booking,
live circuit state), top 10 sectors, top 10 hotel destinations and failure reasons.

Until the reporting service exists, `src/reports.ts` generates this from a seeded, repeatable demo
history, and every response carries `demoData: true`. The real source is the booking databases per
bank plus the supplier gateway's call metrics, feeding the analytics store; the response shape stays.
