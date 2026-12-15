import { createHmac, timingSafeEqual } from "node:crypto";

/**
 * What a staff member may do. Everyone signed in may read their own bank's settings.
 * - branding: theme, colours, fonts, logo, points name, home layout
 * - rules: search results policy (strategy, markups, promotions, guardrails)
 * - suppliers: switch suppliers on or off for the bank
 * - users: add console users, change their rights, disable them, set the sign-in policy
 * - reports: see supplier and sales reports, which include margins
 * Rights are kept per user in tenant config (console users), set by the bank's own admins.
 */
export type Role = "branding" | "rules" | "suppliers" | "users" | "reports";
export const ROLES: readonly Role[] = ["branding", "rules", "suppliers", "users", "reports"];

/** Tenant config stores roles in capitals. */
export const toRoles = (upstream: unknown): Role[] =>
  (Array.isArray(upstream) ? upstream : []).map((r) => String(r).toLowerCase()).filter((r): r is Role => (ROLES as readonly string[]).includes(r));

/**
 * A signed-in staff member. Kept in a signed, HTTP-only cookie.
 * Bank staff: the tenant is fixed at sign-in. Platform operators (our own operations team):
 * the tenant is empty until they choose a bank on the All banks screen, and changes only
 * through that screen, which is audited in the bank's own trail.
 */
export interface StaffSession {
  /** The bank being managed; empty for a platform operator who has not chosen one. */
  tenant: string;
  staffId: string;
  name: string;
  title: string;
  roles: Role[];
  /** True for platform operators, who may switch between banks. */
  platform?: boolean;
  /** Expiry, seconds since epoch. */
  exp: number;
}

export const STAFF_COOKIE = "tp_staff";
export const STAFF_SESSION_SECONDS = 8 * 60 * 60;

export function encodeStaff(session: StaffSession, secret: string): string {
  const payload = Buffer.from(JSON.stringify(session)).toString("base64url");
  return `${payload}.${createHmac("sha256", secret).update(payload).digest("base64url")}`;
}

export function decodeStaff(value: string | undefined, secret: string, nowSeconds: number): StaffSession | null {
  if (!value) return null;
  const [payload, signature] = value.split(".");
  if (!payload || !signature) return null;
  const expected = Buffer.from(createHmac("sha256", secret).update(payload).digest("base64url"));
  const given = Buffer.from(signature);
  if (expected.length !== given.length || !timingSafeEqual(expected, given)) return null;
  try {
    const session = JSON.parse(Buffer.from(payload, "base64url").toString("utf8")) as StaffSession;
    return session.exp >= nowSeconds ? session : null;
  } catch {
    return null;
  }
}

export interface DemoStaff {
  id: string;
  name: string;
  title: string;
  roles: Role[];
}

/** Fictional members of the platform's own operations team, who look after every bank. */
export const PLATFORM_STAFF: DemoStaff[] = [
  { id: "arun", name: "Arun Verma", title: "Platform operations", roles: [...ROLES] },
];
