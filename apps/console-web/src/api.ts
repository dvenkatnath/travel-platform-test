/** Types and calls for the console BFF. Shapes mirror the platform APIs (see the service READMEs). */

export type ThemeName = "CLASSIC" | "PREMIUM" | "VIVID";
export type WidgetType = "GREET" | "TABS" | "SEARCH" | "BALANCE" | "OFFER" | "TRIPS" | "TRUST";
export type Role = "branding" | "rules" | "suppliers" | "users" | "reports";

/** A console user as tenant config holds them. Roles come back in capitals. */
export interface ConsoleUser {
  id: string;
  name: string;
  email: string;
  title: string | null;
  roles: string[];
  status: "INVITED" | "ACTIVE" | "DISABLED";
  createdAt: string;
  lastSignInAt: string | null;
}

export interface SignInPolicy { sessionHours: number; mfaRequired: boolean; emailDomain: string | null }

export interface Me {
  /** The bank being managed; empty for a platform operator on the All banks screen. */
  tenant: string;
  tenantName: string;
  /** Platform operations team: can see every bank and open any of them. */
  platform?: boolean;
  staffId: string;
  name: string;
  title: string;
  roles: Role[];
}

export interface DemoBank {
  id: string;
  displayName: string;
  staff: Array<{ id: string; name: string; title: string; invited?: boolean }>;
}

export interface Branding {
  theme: ThemeName;
  primaryColor: string;
  accentColor: string;
  logoUrl: string | null;
  headingFont: string | null;
  bodyFont: string | null;
  effectiveFonts?: { heading: string; body: string };
  pointsName: string;
  pointsDisplay: PointsDisplay;
}

/** How customer fares present points. The rupee value of a point stays in the bank's loyalty system. */
export interface PointsDisplay { mode: "OFF_FARE" | "EARN"; earnPercent: string }

export interface LayoutVersion {
  version: number;
  widgets: WidgetType[];
  active: boolean;
  note: string | null;
  createdAt: string;
}

export interface Experience {
  tenant: { id: string; displayName: string; status: string };
  branding: Branding & { effectiveFonts: { heading: string; body: string } };
  layout: LayoutVersion;
}

export interface Match {
  origin?: string | null;
  destination?: string | null;
  carrier?: string | null;
  fareType?: string | null;
  segment?: string | null;
}

export type Strategy = "CUSTOMER_FIRST" | "BALANCED" | "MARGIN_FIRST";

export interface MarkupRule { name: string; match?: Match | null; percent: number; fixedInr: number }

export interface Promotion {
  id: string;
  label: string;
  match?: Match | null;
  percentOff?: number | null;
  fixedOffInr?: number | null;
  maxOffInr?: number | null;
  validFrom?: string | null;
  validTo?: string | null;
  fundedBy: "BANK" | "PLATFORM";
}

export interface Guardrails { minMarginInr: number; maxMarkupPercent: number; maxTopPickPremiumPercent: number }

export interface Policy {
  strategy: Strategy;
  defaultMarkup: MarkupRule;
  markupRules: MarkupRule[];
  promotions: Promotion[];
  guardrails: Guardrails;
}

export interface Money { amount: string; currency: string }

export interface Decision {
  journeyKey: string;
  fareFamily: string;
  supplierId: string;
  net: Money;
  markupRule: string;
  markup: Money;
  discount: Money | null;
  promotion: string | null;
  sell: Money;
  margin: Money;
}

export interface SimulationSide {
  summary: { cheapestPrice: Money | null; fastestMinutes: number; fastestPrice: Money | null; recommendedPrice: Money | null } | null;
  topPick: { journeyKey: string; reasons: string[] } | null;
  stats: { offersIn: number; ineligibleRemoved: number; duplicatesRemoved: number; promotionsApplied: number; totalMarginOfShownFromFares: Money | number | string };
  topFive: Decision[];
}

export interface Simulation {
  current: SimulationSide;
  draft: SimulationSide;
  topPickChanged: boolean;
  marginChange: Money;
}

export interface SimSearch { origin: string; destination: string; departureDate: string; adults: number }

export interface Supplier {
  id: string;
  displayName: string;
  enabled: boolean;
  circuit: string;
  version: string | null;
  fareTypes: string[];
}

/** One bank on the All banks screen. Parts that could not be loaded are null. */
export interface TenantSummary {
  id: string;
  displayName: string;
  status: string;
  branding: {
    theme: ThemeName; primaryColor: string; accentColor: string; logoUrl: string | null; pointsName: string;
    pointsDisplay: "OFF_FARE" | "EARN"; earnPercent: string | null;
  } | null;
  layout: { version: number; widgets: number } | null;
  suppliers: { enabled: number; total: number } | null;
  strategy: string | null;
  lastChange: { at: string; staffName: string; action: string } | null;
}

export interface AuditEntry {
  at: string;
  staffName: string;
  action: string;
  detail: string;
  outcome: "ok" | "rejected" | "failed";
}

export class SignedOut extends Error {}

export class ApiError extends Error {
  readonly status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

export type ReportProduct = "ALL" | "FLIGHTS" | "HOTELS";

export interface SupplierScore {
  id: string; name: string; product: "FLIGHTS" | "HOTELS";
  bookings: number; value: number; margin: number; marginPct: number; share: number; valueChangePct: number | null;
  uptimePct: number; p50Ms: number; p95Ms: number; errorPct: number; confirmPct: number; confirmSeconds: number;
  priceChangePct: number; lookToBook: number; healthNow: string | null;
}

export interface SupplierReport {
  demoData: boolean; note: string;
  period: { days: number; from: string; to: string };
  product: ReportProduct;
  totals: {
    bookings: number; value: number; margin: number; marginPct: number; avgValue: number; conversionPct: number; failedPct: number;
    valueChangePct: number | null; bookingsChangePct: number | null; marginChangePct: number | null; pointsValuePct: number;
  };
  daily: Array<{ date: string; bookings: number; value: number; margin: number }>;
  suppliers: SupplierScore[];
  sectors: Array<{ origin: string; destination: string; bookings: number; value: number; avgFare: number; topSupplier: string | null }>;
  destinations: Array<{ city: string; bookings: number; roomNights: number; value: number; avgNightlyRate: number; topSupplier: string | null }>;
  failures: Array<{ reason: string; count: number }>;
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = method === "GET" ? {} : { "x-tp-console": "1" };
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const res = await fetch(path, { method, headers, credentials: "same-origin", ...(body !== undefined ? { body: JSON.stringify(body) } : {}) });
  if (res.status === 401) throw new SignedOut();
  const data = (await res.json().catch(() => null)) as unknown;
  if (!res.ok) {
    throw new ApiError(res.status, (data as { detail?: string } | null)?.detail ?? "Something went wrong. Please try again.");
  }
  return data as T;
}

export const api = {
  demoBanks: () => request<DemoBank[]>("GET", "/auth/mock/staff"),
  platformStaff: () => request<DemoBank["staff"]>("GET", "/auth/mock/platform-staff"),
  tenants: () => request<TenantSummary[]>("GET", "/api/platform/tenants"),
  enterTenant: (tenant: string) => request<{ tenant: string; tenantName: string }>("POST", "/api/platform/enter", { tenant }),
  users: () => request<ConsoleUser[]>("GET", "/api/users"),
  inviteUser: (u: { name: string; email: string; title: string; roles: Role[] }) => request<ConsoleUser>("POST", "/api/users", u),
  updateUser: (id: string, change: { roles: Role[]; status: ConsoleUser["status"]; title: string | null }) =>
    request<ConsoleUser>("PUT", `/api/users/${encodeURIComponent(id)}`, change),
  signInPolicy: () => request<SignInPolicy>("GET", "/api/sign-in-policy"),
  saveSignInPolicy: (p: SignInPolicy) => request<SignInPolicy>("PUT", "/api/sign-in-policy", p),
  supplierReport: (days: number, product: ReportProduct, scope: "bank" | "platform") =>
    request<SupplierReport>("GET", `/api/${scope === "platform" ? "platform/" : ""}reports/suppliers?days=${days}&product=${product}`),
  exitTenant: () => request<{ ok: boolean }>("POST", "/api/platform/exit"),
  me: () => request<Me>("GET", "/api/me"),
  logout: () => request<{ ok: boolean }>("POST", "/api/logout"),
  audit: () => request<AuditEntry[]>("GET", "/api/audit"),
  experience: () => request<Experience>("GET", "/api/experience"),
  saveBranding: (b: Branding) => request<Branding>("PUT", "/api/branding", b),
  switchTheme: (theme: ThemeName, applyPresetLayout: boolean) => request<Experience>("PUT", "/api/theme", { theme, applyPresetLayout }),
  layouts: () => request<LayoutVersion[]>("GET", "/api/layouts"),
  saveLayout: (widgets: WidgetType[], activate: boolean, note: string | null) =>
    request<LayoutVersion>("POST", "/api/layouts", { widgets, activate, note }),
  activateLayout: (version: number) => request<LayoutVersion>("POST", `/api/layouts/${version}/activate`),
  policy: () => request<Policy>("GET", "/api/srp/policy"),
  savePolicy: (p: Policy) => request<Policy>("PUT", "/api/srp/policy", p),
  simulate: (policy: Policy, search: SimSearch, segment: string | null) =>
    request<Simulation>("POST", "/api/srp/simulate", { policy, search, customer: segment ? { segment, eligibleFareTypes: [] } : null }),
  suppliers: () => request<Supplier[]>("GET", "/api/suppliers"),
  switchSupplier: (id: string, enabled: boolean) => request<Supplier>("PUT", `/api/suppliers/${encodeURIComponent(id)}`, { enabled }),
};
