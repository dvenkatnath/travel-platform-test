# 0004. Server-driven bank experience: theme, branding and versioned widget layouts

Date: 2026-12-13 · Status: Accepted

## Context

G asked for 2 to 3 genuinely distinct themes, an easy way to apply each bank's branding, and a widget-based home screen whose layout can be composed per bank (BRD TEN-8). The approved designs define three themes (Classic, Premium, Vivid) and seven home widgets.

## Decision

The `tenant-config` service (Platform domain) owns each bank's experience in the shared control-plane database. It holds no personal data.

- **Theme** sets layout and feel and brings default fonts and a preset layout. **Branding** (primary and accent colour, logo, optional fonts, points name) sits on top. Fonts left empty follow the theme.
- **Layouts** are ordered lists of widget types. `SEARCH` is mandatory and widgets appear at most once. Price, checkout and payment screens are fixed, not widgets.
- Layouts are **versioned and immutable**. Publishing creates a new version; rollback re-activates an old one. Switching theme with `applyPresetLayout` publishes the preset as a new version, so the previous look is one call away.
- **Guardrails** run in the domain, not the UI: the primary colour must give white text WCAG AA contrast (4.5:1), fonts come from the shipped set, logos are https or our asset path.
- The customer BFF reads `GET /api/v1/tenants/{id}/experience`, cached by ETag. Suspended banks return 404 so nothing renders.

## Consequences

- Rebranding a bank in a demo is a couple of API calls, and the console (M6) is a thin UI over this API.
- Adding a widget means adding an enum value here and a component in the front end's widget registry.
- Write endpoints have no staff authentication yet; the console BFF adds it with per-bank roles in M6. The service must not be exposed publicly before then.
