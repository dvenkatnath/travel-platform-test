# customer-web

The customer travel app a bank opens in its web view. One build serves every bank: the bank's theme, colours, fonts, points name and home layout come from the tenant config service through the BFF ([ADR 0007](../../docs/adr/0007-customer-app-and-bff.md)).

```bash
pnpm --filter @tp/customer-web dev     # http://localhost:5173, proxies /api and /sso to the BFF on :8090
pnpm --filter @tp/customer-web test    # vitest + Testing Library
pnpm --filter @tp/customer-web build
```

To run the full demo locally start, in order: the stack (`make up`), `tenant-config`, `supplier-gateway`, `srp-decision`, `loyalty`, `payments`, `booking`, the BFF, then this app. Open http://localhost:5173 and pick a fictional customer of Aurora Bank (Premium), Meridian Bank (Classic) or Saffron Finance (Vivid).

| Path | What |
| --- | --- |
| `src/theme/` | Theme tokens per theme, brand colour helpers, `ThemeRoot` that sets CSS variables |
| `src/widgets/` | Home widgets (GREET, TABS, SEARCH, BALANCE, OFFER, TRIPS, TRUST) and the registry |
| `src/screens/` | Demo sign-in gate, Home, Results (date strip, sorts with values, explained top pick), fare sheet, Review (prefilled from the bank), Pay (points slider plus card or UPI), Processing, Done |
| `src/points.ts` | Points maths matching the loyalty service (value rounds down, never over-pays) |
| `public/assets/demo/` | Placeholder logos for the fictional demo banks |

## Console live preview

Opened with `?preview=1`, the app shows the home screen for a sample customer and renders whatever draft the bank console posts to it (`src/preview/`). It accepts messages only from the origins in `VITE_CONSOLE_ORIGINS` (default `http://localhost:5174`) and only well-formed drafts. In production the app is served with `Content-Security-Policy: frame-ancestors` limited to the console's origin.
