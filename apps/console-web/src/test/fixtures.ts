import { vi } from "vitest";
import type { Experience, LayoutVersion, Me, Policy, Simulation, Supplier } from "../api";

export const me = (roles: Me["roles"] = ["branding", "rules", "suppliers"]): Me => ({
  tenant: "aurora", tenantName: "Aurora Bank", staffId: "priya", name: "Priya Menon", title: "Digital products admin", roles,
});

export const experience = (): Experience => ({
  tenant: { id: "aurora", displayName: "Aurora Bank", status: "ACTIVE" },
  branding: {
    theme: "PREMIUM", primaryColor: "#1E3A8A", accentColor: "#D4B57A", logoUrl: "/assets/demo/aurora/logo.svg",
    headingFont: null, bodyFont: null, effectiveFonts: { heading: "Instrument Serif", body: "DM Sans" }, pointsName: "Aurora Points",
    pointsDisplay: { mode: "OFF_FARE", earnPercent: "2" },
  },
  layout: { version: 2, widgets: ["GREET", "SEARCH", "BALANCE", "TRUST", "OFFER"], active: true, note: null, createdAt: "2026-12-13T08:00:00Z" },
});

export const layouts = (): LayoutVersion[] => [
  { version: 1, widgets: ["SEARCH"], active: false, note: "Seed", createdAt: "2026-12-12T08:00:00Z" },
  experience().layout,
];

export const policy = (): Policy => ({
  strategy: "BALANCED",
  defaultMarkup: { name: "Standard", percent: 3, fixedInr: 99, match: null },
  markupRules: [{ name: "Metro routes", match: { origin: "DEL", destination: "BOM" }, percent: 2.5, fixedInr: 99 }],
  promotions: [{ id: "aurora-card-300", label: "₹300 off with Aurora card", fixedOffInr: 300, fundedBy: "BANK", match: null }],
  guardrails: { minMarginInr: 100, maxMarkupPercent: 8, maxTopPickPremiumPercent: 10 },
});

const m = (amount: string) => ({ amount, currency: "INR" });
const side = (pick: string, margin: string) => ({
  summary: { cheapestPrice: m("5378"), fastestMinutes: 125, fastestPrice: m("6100"), recommendedPrice: m("5600") },
  topPick: { journeyKey: pick, reasons: ["Non-stop"] },
  stats: { offersIn: 24, ineligibleRemoved: 0, duplicatesRemoved: 3, promotionsApplied: 6, totalMarginOfShownFromFares: m(margin) },
  topFive: [{ journeyKey: pick, fareFamily: "Saver", supplierId: "mock-a", net: m("5200"), markupRule: "Standard", markup: m("255"),
    discount: m("300"), promotion: "aurora-card-300", sell: m("5155"), margin: m("255") }],
});

export const simulation = (): Simulation => ({ current: side("K7-101", "4200"), draft: side("M9-220", "4650"), topPickChanged: true, marginChange: m("450") });

export const suppliers = (): Supplier[] => [
  { id: "mock-a", displayName: "Mock flights A", enabled: true, circuit: "CLOSED", version: "1.0.0", fareTypes: ["PUBLISHED"] },
  { id: "mock-b", displayName: "Mock flights B", enabled: false, circuit: "OPEN", version: "1.0.0", fareTypes: ["PUBLISHED", "STUDENT"] },
];

export interface Seen { method: string; url: string; body: unknown; headers: Record<string, string> }

/** Routes fetch calls to canned answers; records what the console sent. */
export function mockFetch(routes: Record<string, (body: unknown) => { status?: number; body: unknown }>) {
  const seen: Seen[] = [];
  const fn = vi.fn(async (url: string, init?: RequestInit) => {
    const method = init?.method ?? "GET";
    const body = init?.body ? JSON.parse(String(init.body)) : undefined;
    seen.push({ method, url, body, headers: (init?.headers ?? {}) as Record<string, string> });
    const route = routes[`${method} ${url}`];
    if (!route) return new Response(JSON.stringify({ detail: `no route ${method} ${url}` }), { status: 404 });
    const r = route(body);
    return new Response(JSON.stringify(r.body), { status: r.status ?? 200, headers: { "Content-Type": "application/json" } });
  });
  vi.stubGlobal("fetch", fn);
  return seen;
}
