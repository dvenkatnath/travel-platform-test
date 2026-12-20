import { createHmac, timingSafeEqual } from "node:crypto";

/**
 * The bank's SSO hand-off token. The bank app signs it with a secret shared with us (one per
 * bank) and opens our web view with it. Production banks will use OIDC with PKCE or a signed
 * JWT (architecture doc, "Bank integrations"); this compact HMAC format keeps the demo
 * dependency-free while enforcing the same checks: right bank, valid signature, not expired.
 */
export interface HandoffClaims {
  /** Bank (tenant) id. */
  bank: string;
  /** The bank's opaque customer reference. Never a PAN, account number or phone number. */
  sub: string;
  firstName: string;
  /** The bank's customer tier, for SRP markup rules. */
  segment: string;
  /** Special fares the bank vouches the customer may buy. */
  eligibleFareTypes: string[];
  pointsBalance: number;
  /**
   * Optional profile the bank shares so checkout can be prefilled (DPDP: shared with the
   * customer's consent, used only for this booking). Names as on the customer's ID.
   */
  profile?: { title?: string; lastName?: string; email?: string; phone?: string };
  /** Expiry, seconds since epoch. Hand-off tokens live for a minute or two. */
  exp: number;
}

const b64 = (s: string) => Buffer.from(s, "utf8").toString("base64url");
const sign = (payload: string, secret: string) => createHmac("sha256", secret).update(payload).digest("base64url");

export function issueHandoff(claims: HandoffClaims, secret: string): string {
  const payload = b64(JSON.stringify(claims));
  return `${payload}.${sign(payload, secret)}`;
}

export class HandoffError extends Error {}

/** Verifies a token for the bank it claims, using that bank's own secret. */
export function verifyHandoff(token: string, secrets: Record<string, string>, nowSeconds: number): HandoffClaims {
  const [payload, signature, extra] = token.split(".");
  if (!payload || !signature || extra !== undefined) throw new HandoffError("Malformed token");
  let claims: HandoffClaims;
  try {
    claims = JSON.parse(Buffer.from(payload, "base64url").toString("utf8")) as HandoffClaims;
  } catch {
    throw new HandoffError("Malformed token");
  }
  // Own keys only: a token naming "constructor" or "__proto__" must not find an inherited value.
  const secret = typeof claims.bank === "string" && Object.hasOwn(secrets, claims.bank) ? secrets[claims.bank] : undefined;
  if (!secret) throw new HandoffError("Unknown bank");
  const expected = Buffer.from(sign(payload, secret));
  const given = Buffer.from(signature);
  if (expected.length !== given.length || !timingSafeEqual(expected, given)) throw new HandoffError("Bad signature");
  if (typeof claims.exp !== "number" || claims.exp < nowSeconds) throw new HandoffError("Token expired");
  return claims;
}
