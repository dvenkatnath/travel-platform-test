# 0007. Customer app: themed tokens, server-driven widgets, thin BFF owning the session

Date: 2026-12-13 · Status: Accepted

## Context

The customer front end runs inside each bank's app as a web view. Banks must look genuinely different (three approved themes: Classic, Premium, Vivid, plus the bank's colours, fonts, logo and points name), and each bank composes its own home screen from widgets (BRD TEN-8). The customer arrives already signed in to their bank, so the app must never ask them to log in, and nothing in the browser may decide which bank or customer segment it is.

## Decision

**One app, three themes as tokens.** `apps/customer-web` (React 19, Vite) turns the experience document from the tenant config service into design tokens (`src/theme/themes.ts`, ported from the approved design canvas) and sets them as CSS custom properties on the root. Components read variables only; a theme's layout differences (card, row and tile result lists) are a class on the root. Ink on brand colours is chosen by WCAG luminance, and a test checks 4.5:1 contrast for every demo brand on every theme.

**Server-driven home.** The home screen renders `layout.widgets` in order through a registry (`src/widgets/registry.tsx`). A widget name the build does not know is skipped, so a newer layout published in the console never breaks an older app. Widgets receive data as props and never fetch on their own. Search is required by the tenant config service; price, fare choice and checkout screens are fixed, not widgets.

**Thin BFF owns identity.** `bff/customer-bff` (Fastify, TypeScript) verifies the bank's signed hand-off token with that bank's own secret, then sets a signed, HTTP-only, 30-minute session cookie. Every API call takes the tenant and the customer's segment and eligible fare types from the session, never from the request body, and forwards the tenant as `X-Tenant-Id` to platform services. The BFF holds no state of its own beyond the cookie and does no business logic: pricing and ranking stay in `srp-decision`.

**Mock bank sign-in for demos.** With `MOCK_IDP=true` the BFF serves a picker of fictional customers per demo bank and issues hand-off tokens the same way a bank would, so the demo path exercises the real verification code. Production banks integrate through OIDC with PKCE or a bank-signed token (architecture doc, "Bank integrations").

## Consequences

- Adding a theme means adding one token set; adding a widget means one component plus a registry entry and a tenant-config enum value.
- The cookie is first-party because the app and BFF share an origin (Vite proxies in development, one ingress in the demo environment).
- Fonts load from Google Fonts in local demos only; the demo environment self-hosts them so no request leaves approved domains.
- Review, traveller details and points-plus-pay arrive with the booking saga in M5.
