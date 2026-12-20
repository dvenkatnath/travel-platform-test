import cookie from "@fastify/cookie";
import Fastify, { type FastifyInstance, type FastifyReply, type FastifyRequest } from "fastify";
import type { Config } from "./config.ts";
import { HandoffError, issueHandoff, verifyHandoff } from "./handoff.ts";
import { HotelQueryError, searchHotels, type HotelQuery } from "./hotels.ts";
import { PERSONAS } from "./personas.ts";
import { SESSION_COOKIE, SESSION_SECONDS, type Session, decodeSession, encodeSession, sessionFrom } from "./session.ts";

export interface Deps {
  config: Config;
  fetch: typeof fetch;
  now: () => number;
}

const nowSeconds = (deps: Deps) => Math.floor(deps.now() / 1000);

/**
 * The customer BFF. Two rules hold everywhere:
 * 1. The tenant comes only from the signed session, never from the browser.
 * 2. Customer context sent to the SRP layer (segment, eligible fares) comes only from the bank's hand-off.
 */
export function buildApp(deps: Deps): FastifyInstance {
  const { config } = deps;
  const app = Fastify({ logger: false });
  app.register(cookie);

  // A platform service that cannot be reached (fetch throws) is a plain 502 with a message the app
  // can show, never a raw 500 with internal error text. Bad requests keep their own status.
  app.setErrorHandler((error: { statusCode?: number }, _req, reply) => {
    if (error.statusCode !== undefined && error.statusCode >= 400 && error.statusCode < 500) return reply.send(error);
    return reply.code(502).send({ detail: "Travel is unavailable right now. Please try again." });
  });

  const requireSession = (req: FastifyRequest, reply: FastifyReply): Session | null => {
    const session = decodeSession(req.cookies[SESSION_COOKIE], config.sessionSecret, nowSeconds(deps));
    if (!session) {
      reply.code(401).send({ detail: "Please open travel from your bank app again." });
      return null;
    }
    return session;
  };

  // --- Bank SSO hand-off -------------------------------------------------------------

  app.get<{ Querystring: { token?: string } }>("/sso/handoff", async (req, reply) => {
    try {
      const claims = verifyHandoff(req.query.token ?? "", config.bankSecrets, nowSeconds(deps));
      const session = sessionFrom(claims, nowSeconds(deps));
      reply.setCookie(SESSION_COOKIE, encodeSession(session, config.sessionSecret), {
        path: "/",
        httpOnly: true,
        sameSite: "lax",
        secure: !config.mockIdp,
        maxAge: SESSION_SECONDS,
      });
      return reply.redirect(config.appUrl);
    } catch (e) {
      if (e instanceof HandoffError) return reply.code(401).send({ detail: "Sign-in from your bank could not be verified." });
      throw e;
    }
  });

  if (config.mockIdp) {
    // Stands in for each bank's app during demos: pick a fictional customer, get handed off.
    app.get<{ Querystring: { bank?: string; persona?: string } }>("/sso/mock/login", async (req, reply) => {
      const bank = req.query.bank ?? "";
      const personas = Object.hasOwn(PERSONAS, bank) ? PERSONAS[bank] : undefined;
      if (!personas) return reply.code(404).send({ detail: "Unknown demo bank" });
      const persona = personas.find((p) => p.id === req.query.persona) ?? personas[0]!;
      const token = issueHandoff({ ...persona.claims, bank, exp: nowSeconds(deps) + 120 }, config.bankSecrets[bank]!);
      return reply.redirect(`/sso/handoff?token=${encodeURIComponent(token)}`);
    });

    app.get("/sso/mock/personas", async () =>
      Object.fromEntries(Object.entries(PERSONAS).map(([bank, list]) => [bank, list.map(({ id, label }) => ({ id, label }))])),
    );
  }

  app.post("/api/session/logout", async (_req, reply) => {
    reply.clearCookie(SESSION_COOKIE, { path: "/" });
    return { ok: true };
  });

  // --- Customer API ------------------------------------------------------------------

  app.get("/api/session", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    return {
      tenant: s.tenant, firstName: s.firstName, segment: s.segment, pointsBalance: s.pointsBalance,
      eligibleFareTypes: s.eligibleFareTypes, profile: s.profile ?? {},
    };
  });

  app.get("/api/experience", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    const res = await deps.fetch(`${config.tenantConfigUrl}/api/v1/tenants/${encodeURIComponent(s.tenant)}/experience`);
    if (!res.ok) return reply.code(502).send({ detail: "Travel is unavailable right now." });
    reply.header("Cache-Control", "private, max-age=60");
    return res.json();
  });

  interface ResultsBody {
    origin: string;
    destination: string;
    departureDate: string;
    adults?: number;
    children?: number;
    infants?: number;
    cabin?: string;
    sort?: string;
  }

  app.post<{ Body: ResultsBody }>("/api/flights/results", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    const { sort, ...search } = req.body ?? ({} as ResultsBody);
    const res = await deps.fetch(`${config.srpUrl}/api/v1/flights/results`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Tenant-Id": s.tenant },
      body: JSON.stringify({
        search,
        customer: { segment: s.segment, eligibleFareTypes: s.eligibleFareTypes },
        sort: sort ?? "RECOMMENDED",
      }),
    });
    const body = await res.json().catch(() => ({ detail: "Flights are unavailable right now." }));
    return reply.code(res.status).send(body);
  });

  // --- Checkout -----------------------------------------------------------------------

  const json = { "Content-Type": "application/json" };
  const tenantHeaders = (s: Session) => ({ ...json, "X-Tenant-Id": s.tenant });
  const customerContext = (s: Session) => ({ segment: s.segment, eligibleFareTypes: s.eligibleFareTypes });

  /** Live points balance from the bank's loyalty system. 503 tells the app to hide the points option. */
  app.get("/api/points", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    const res = await deps.fetch(`${config.loyaltyUrl}/api/v1/members/${encodeURIComponent(s.sub)}/points`, { headers: tenantHeaders(s) })
      .catch(() => null);
    if (!res?.ok) return reply.code(503).send({ detail: "Points are unavailable right now." });
    return res.json();
  });

  interface QuoteBody { offerRef: string; search: Record<string, unknown> }

  /** Checkout price for the chosen fare. Net price, margin and supplier stay on the server. */
  app.post<{ Body: QuoteBody }>("/api/flights/quote", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    const { offerRef, search } = req.body ?? ({} as QuoteBody);
    const res = await deps.fetch(`${config.srpUrl}/api/v1/flights/quote`, {
      method: "POST", headers: tenantHeaders(s),
      body: JSON.stringify({ offerRef, search, customer: customerContext(s) }),
    });
    if (res.status === 410 || res.status === 403) return reply.code(410).send({ detail: "This fare is no longer available." });
    if (!res.ok) return reply.code(res.status === 400 ? 400 : 502).send({ detail: "Could not check the price. Please try again." });
    const q = (await res.json()) as Record<string, any>;
    const discounted = Number(q.discount?.amount ?? 0) > 0;
    return {
      offerRef: q.offerRef, segments: q.segments, fareFamily: q.fareFamily, fareType: q.fareType,
      refundable: q.refundable, checkedBaggageKg: q.checkedBaggageKg, seatsLeft: q.seatsLeft, expiresAt: q.expiresAt,
      price: q.sell, strikePrice: discounted ? q.gross : null, promotion: q.promotion ?? null,
    };
  });

  /** Starts a booking for the signed-in customer. Who the customer is comes from the session only. */
  app.post<{ Body: Record<string, unknown> }>("/api/bookings", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    const { offerRef, search, expectedPrice, pointsToUse, payment, travellers, contact,
      returnOfferRef, returnSearch, returnExpectedPrice } = req.body ?? {};
    const res = await deps.fetch(`${config.bookingUrl}/api/v1/bookings`, {
      method: "POST", headers: tenantHeaders(s),
      body: JSON.stringify({
        customer: { ref: s.sub, ...customerContext(s) },
        offerRef, search, expectedPrice, pointsToUse: pointsToUse ?? 0, payment, travellers, contact,
        // Round trips only; the booking service checks the return flies back the same way.
        ...(returnOfferRef ? { returnOfferRef, returnSearch, returnExpectedPrice } : {}),
      }),
    });
    const body = await res.json().catch(() => ({ detail: "Booking is unavailable right now." }));
    return reply.code(res.status).send(body);
  });

  app.get<{ Params: { id: string } }>("/api/bookings/:id", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    if (!/^BK[A-Z0-9]{8}$/.test(req.params.id)) return reply.code(404).send({ detail: "Booking not found." });
    const res = await deps.fetch(
      `${config.bookingUrl}/api/v1/bookings/${req.params.id}?customerRef=${encodeURIComponent(s.sub)}`, { headers: tenantHeaders(s) });
    if (res.status === 404) return reply.code(404).send({ detail: "Booking not found." });
    if (!res.ok) return reply.code(502).send({ detail: "Could not load the booking." });
    reply.header("Cache-Control", "no-store");
    return res.json();
  });

  app.get("/api/trips", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    const res = await deps.fetch(`${config.bookingUrl}/api/v1/customers/${encodeURIComponent(s.sub)}/bookings`, { headers: tenantHeaders(s) })
      .catch(() => null);
    if (!res?.ok) return reply.code(502).send({ detail: "Trips are unavailable right now." });
    return res.json();
  });

  // --- Hotels (demo stand-in until a hotel supplier is connected) -----------------------

  app.post<{ Body: HotelQuery }>("/api/hotels/search", async (req, reply) => {
    const s = requireSession(req, reply);
    if (!s) return reply;
    try {
      return { hotels: searchHotels(req.body ?? ({} as HotelQuery)), note: "Demo hotels. Hotel booking arrives with the first hotel supplier." };
    } catch (e) {
      if (e instanceof HotelQueryError) return reply.code(400).send({ detail: e.message });
      throw e;
    }
  });

  app.get("/healthz", async () => ({ status: "UP" }));

  return app;
}
