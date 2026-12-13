import { createHmac, timingSafeEqual } from "node:crypto";
import type { HandoffClaims } from "./handoff.ts";

/** What the BFF remembers about a signed-in customer. Kept in a signed, HTTP-only cookie. */
export interface Session {
  tenant: string;
  sub: string;
  firstName: string;
  segment: string;
  eligibleFareTypes: string[];
  pointsBalance: number;
  profile: { title?: string; lastName?: string; email?: string; phone?: string };
  /** Expiry, seconds since epoch. */
  exp: number;
}

export const SESSION_COOKIE = "tp_session";
export const SESSION_SECONDS = 30 * 60;

export function sessionFrom(claims: HandoffClaims, nowSeconds: number): Session {
  return {
    tenant: claims.bank,
    sub: claims.sub,
    firstName: claims.firstName,
    segment: claims.segment,
    eligibleFareTypes: claims.eligibleFareTypes,
    pointsBalance: claims.pointsBalance,
    profile: claims.profile ?? {},
    exp: nowSeconds + SESSION_SECONDS,
  };
}

export function encodeSession(session: Session, secret: string): string {
  const payload = Buffer.from(JSON.stringify(session)).toString("base64url");
  return `${payload}.${createHmac("sha256", secret).update(payload).digest("base64url")}`;
}

export function decodeSession(value: string | undefined, secret: string, nowSeconds: number): Session | null {
  if (!value) return null;
  const [payload, signature] = value.split(".");
  if (!payload || !signature) return null;
  const expected = Buffer.from(createHmac("sha256", secret).update(payload).digest("base64url"));
  const given = Buffer.from(signature);
  if (expected.length !== given.length || !timingSafeEqual(expected, given)) return null;
  try {
    const session = JSON.parse(Buffer.from(payload, "base64url").toString("utf8")) as Session;
    return session.exp >= nowSeconds ? session : null;
  } catch {
    return null;
  }
}
