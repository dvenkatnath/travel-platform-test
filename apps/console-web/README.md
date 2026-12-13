# console-web

The bank console ([ADR 0009](../../docs/adr/0009-bank-console.md)), following the approved console designs.

```bash
pnpm --filter @tp/console-web dev     # http://localhost:5174, proxies /api and /auth to the console BFF on :8091
pnpm --filter @tp/console-web test    # vitest + Testing Library
pnpm --filter @tp/console-web build
```

Pages: **Theme and branding** (theme, colours with a contrast check, fonts, logo, points name, optional switch to the theme's starting layout), **Home layout** (presets, show, hide, reorder, save draft, publish, version history with rollback), **Search rules** (strategy, standard markup, guardrails, markup rules in priority order, promotions, simulation of the draft against the published rules on a live search), **Suppliers** (health and on/off for this bank) and **Recent changes**.

The live preview frames the real customer app (`VITE_CUSTOMER_APP_URL`, default `http://localhost:5173`) with `?preview=1`, so run the customer app too. For the full local demo start the services and BFFs as in the customer app README, then `console-bff` and this app, and sign in as a fictional staff member.
