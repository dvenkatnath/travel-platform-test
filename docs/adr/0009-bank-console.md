# 0009: Bank console

- Status: Accepted
- Date: 2026-12-13

## Context

Each bank's staff need to brand the product, compose the home screen, tune how search results are priced and ranked, and switch suppliers, without calling us. The platform services already expose these settings per tenant (ADRs 0004 to 0006); they trust their caller and are never on the internet. The console must add staff identity, per-bank isolation, permissions and an audit trail, and must show changes before they go live.

## Decision

- **A console BFF owns staff identity.** Staff sign in through their bank's workforce IdP (a mock sign-in with fictional staff in demos). The signed, HTTP-only, `SameSite=Strict` cookie fixes the tenant at sign-in; every upstream call takes the tenant from it, never from the URL or body, so staff of one bank cannot reach another bank's settings.
- **Roles per area.** `branding` (theme, colours, fonts, logo, points name, home layout), `rules` (search results policy, including simulation, which shows margins) and `suppliers`. Everyone signed in can read their bank's settings. The UI greys out what a role cannot change; the BFF enforces it.
- **Every write is audited,** accepted, refused or failed, with staff, action and detail. The JSON log line is the durable record; the BFF keeps recent entries per bank for the console's Recent changes page.
- **Writes need a custom header** (`x-tp-console: 1`) as a CSRF defence on top of `SameSite=Strict`.
- **Upstream validation passes through.** The services remain the source of truth for rules (for example the 4.5 contrast floor on brand colours); the console repeats cheap checks for instant feedback but never replaces them. Upstream 5xx becomes a plain 502 with no internals.
- **The live preview is the real customer app,** framed with `?preview=1` and driven by `postMessage` drafts, origin-checked both ways. There is one implementation of themes and widgets, so the preview cannot drift from what customers see.
- **Layouts are versioned;** staff can save a draft version, publish, or make any earlier version live again (rollback).

## Consequences

- Adding a console area means a BFF route with a role and an audit line, plus a page; no service changes.
- The in-memory audit view resets when the BFF restarts; the log pipeline is the record. A persistent audit store comes with the reporting milestone.
- Branding is not yet versioned like layouts; changes apply on publish and the previous values stay in the audit trail.
