import type { Experience, ThemeName, WidgetType } from "../api";

/**
 * Live preview for the bank console. The console frames this app with `?preview=1` and posts
 * draft settings; the app renders the home screen with sample customer data, so staff see the
 * real themes and widgets before publishing. Nothing here touches a session or the BFF.
 */
export const PREVIEW_MESSAGE = "tp:preview";
export const PREVIEW_READY = "tp:preview-ready";

const THEMES: readonly ThemeName[] = ["CLASSIC", "PREMIUM", "VIVID"];
const WIDGETS: readonly WidgetType[] = ["GREET", "TABS", "SEARCH", "BALANCE", "OFFER", "TRIPS", "TRUST"];
const HEX = /^#[0-9A-Fa-f]{6}$/;

/** Origins allowed to drive the preview: the console, from VITE_CONSOLE_ORIGINS (comma separated). */
export function allowedOrigins(raw: string | undefined): string[] {
  return (raw ?? "http://localhost:5174").split(",").map((s) => s.trim()).filter(Boolean);
}

/** Accepts only a well-formed draft; anything else is ignored. */
export function parsePreview(data: unknown): Experience | null {
  if (!data || typeof data !== "object") return null;
  const msg = data as { type?: unknown; experience?: unknown };
  if (msg.type !== PREVIEW_MESSAGE || !msg.experience || typeof msg.experience !== "object") return null;
  const e = msg.experience as Experience;
  const b = e.branding;
  if (!b || !THEMES.includes(b.theme) || !HEX.test(b.primaryColor) || !HEX.test(b.accentColor)) return null;
  if (typeof b.pointsName !== "string" || !b.effectiveFonts || typeof b.effectiveFonts.heading !== "string" || typeof b.effectiveFonts.body !== "string") return null;
  if (b.logoUrl !== null && typeof b.logoUrl !== "string") return null;
  if (!e.layout || !Array.isArray(e.layout.widgets) || !e.layout.widgets.every((w) => WIDGETS.includes(w))) return null;
  if (!e.tenant || typeof e.tenant.displayName !== "string") return null;
  return e;
}
