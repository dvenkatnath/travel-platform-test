import cookie from "@fastify/cookie";
import Fastify, { type FastifyInstance, type FastifyReply, type FastifyRequest } from "fastify";
import type { Config } from "./config.ts";
import { HandoffError, issueHandoff, verifyHandoff } from "./handoff.ts";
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
      const personas = PERSONAS[bank];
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
    return { tenant: s.tenant, firstName: s.firstName, segment: s.segment, pointsBalance: s.pointsBalance, eligibleFareTypes: s.eligibleFareTypes };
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

  app.get("/healthz", async () => ({ status: "UP" }));

  return app;
}
