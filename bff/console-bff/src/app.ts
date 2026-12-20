import cookie from "@fastify/cookie";
import Fastify, { type FastifyInstance, type FastifyReply, type FastifyRequest } from "fastify";
import { AuditLog } from "./audit.ts";
import { type Product, supplierReport } from "./reports.ts";
import type { Config } from "./config.ts";
import { PLATFORM_STAFF, type Role, ROLES, STAFF_COOKIE, STAFF_SESSION_SECONDS, type StaffSession, decodeStaff, encodeStaff, toRoles } from "./staff.ts";

export interface Deps {
  config: Config;
  fetch: typeof fetch;
  now: () => number;
  audit?: AuditLog;
}

/** Header every state-changing call must carry. A cross-site form or image cannot set it. */
export const CSRF_HEADER = "x-tp-console";

const SUPPLIER_ID = /^[a-z][a-z0-9-]{1,40}$/;

interface Upstream { status: number; body: unknown }

/**
 * The bank console BFF. Rules that hold everywhere:
 * 1. The tenant comes only from the signed staff session, never from the URL or body, so a
 *    staff member of one bank cannot read or change another bank's settings. Only a platform
 *    operator's session can change bank, through /api/platform/enter, which the bank's audit
 *    trail records.
 * 2. Every write needs the matching role and is written to the audit trail, accepted or not.
 *    Bank staff's rights are re-read from tenant config on every write and on /api/me, so a
 *    role taken away or a user disabled takes effect at once, not at the next sign-in.
 * 3. Upstream validation messages (for example a too-light brand colour) pass through to the
 *    console; upstream failures become a plain 502.
 */
export function buildApp(deps: Deps): FastifyInstance {
  const { config } = deps;
  const audit = deps.audit ?? new AuditLog(deps.now);
  const nowSeconds = () => Math.floor(deps.now() / 1000);
  const app = Fastify({ logger: false, bodyLimit: 64 * 1024 });
  app.register(cookie);

  // --- Guards -------------------------------------------------------------------------

  app.addHook("preHandler", async (req, reply) => {
    const writes = req.method !== "GET" && req.method !== "HEAD";
    if (writes && req.url.startsWith("/api/") && req.headers[CSRF_HEADER] !== "1") {
      return reply.code(403).send({ detail: "Missing console request header." });
    }
  });

  /** Anyone signed in, with or without a bank chosen. */
  const sessionOf = (req: FastifyRequest, reply: FastifyReply): StaffSession | null => {
    const staff = decodeStaff(req.cookies[STAFF_COOKIE], config.sessionSecret, nowSeconds());
    if (!staff) {
      reply.code(401).send({ detail: "Please sign in to the console." });
      return null;
    }
    return staff;
  };

  /** Someone working on one bank: its staff, or a platform operator who chose it. */
  const staffOf = (req: FastifyRequest, reply: FastifyReply): StaffSession | null => {
    const staff = sessionOf(req, reply);
    if (staff && !staff.tenant) {
      reply.code(409).send({ detail: "Choose a bank on the All banks screen first." });
      return null;
    }
    return staff;
  };

  const platformOf = (req: FastifyRequest, reply: FastifyReply): StaffSession | null => {
    const staff = sessionOf(req, reply);
    if (staff && !staff.platform) {
      reply.code(403).send({ detail: "Only the platform team can see every bank." });
      return null;
    }
    return staff;
  };

  const setSession = (reply: FastifyReply, session: StaffSession) =>
    reply.setCookie(STAFF_COOKIE, encodeStaff(session, config.sessionSecret), {
      path: "/", httpOnly: true, sameSite: "strict", secure: !config.mockIdp, maxAge: Math.max(0, session.exp - nowSeconds()),
    });

  interface UpstreamUser { id: string; name: string; title: string | null; roles: string[]; status: string }

  /**
   * The staff member's current rights. Platform operators' rights come with their session; bank
   * staff's are read from tenant config, and a disabled or removed user is signed out.
   */
  const fresh = async (staff: StaffSession, reply: FastifyReply): Promise<StaffSession | null> => {
    if (staff.platform) return staff;
    const up = await call(tenantConfig(staff, `/console-users/${encodeURIComponent(staff.staffId)}`));
    if (up.status === 404 || (up.status === 200 && (up.body as UpstreamUser).status === "DISABLED")) {
      reply.clearCookie(STAFF_COOKIE, { path: "/" });
      reply.code(401).send({ detail: "Your console access has been removed. Ask your bank's console admin." });
      return null;
    }
    if (up.status !== 200) {
      reply.code(503).send({ detail: "Your rights could not be checked right now. Please try again." });
      return null;
    }
    return { ...staff, roles: toRoles((up.body as UpstreamUser).roles) };
  };

  /**
   * Someone reading one bank's settings. Their access is re-checked like a write, so a user who
   * was disabled or removed stops seeing the bank's data at once, not when their session ends.
   */
  const readerOf = async (req: FastifyRequest, reply: FastifyReply): Promise<StaffSession | null> => {
    const session = staffOf(req, reply);
    return session ? fresh(session, reply) : null;
  };

  const withRole = async (req: FastifyRequest, reply: FastifyReply, role: Role, action: string): Promise<StaffSession | null> => {
    const session = staffOf(req, reply);
    if (!session) return null;
    const staff = await fresh(session, reply);
    if (!staff) return null;
    if (!staff.roles.includes(role)) {
      audit.record(staff, action, `needs the ${role} role`, "rejected");
      reply.code(403).send({ detail: `Your rights do not include ${role}. Ask your bank's console admin.` });
      return null;
    }
    return staff;
  };

  const call = async (url: string, init?: { method: string; body?: unknown; headers?: Record<string, string> }): Promise<Upstream> => {
    try {
      const res = await deps.fetch(url, {
        method: init?.method ?? "GET",
        headers: { ...(init?.body !== undefined ? { "Content-Type": "application/json" } : {}), ...init?.headers },
        ...(init?.body !== undefined ? { body: JSON.stringify(init.body) } : {}),
      });
      const text = await res.text();
      let body: unknown = null;
      try { body = text ? JSON.parse(text) : null; } catch { body = null; }
      return { status: res.status, body };
    } catch {
      return { status: 503, body: null };
    }
  };

  /** Sends an upstream answer on: 2xx as is, 4xx with its message, anything else as 502. */
  const relay = (reply: FastifyReply, up: Upstream, failMessage: string) => {
    if (up.status >= 200 && up.status < 300) return reply.code(up.status).send(up.body);
    if (up.status >= 400 && up.status < 500 && up.status !== 401) {
      const detail = (up.body as { detail?: string } | null)?.detail ?? failMessage;
      return reply.code([400, 404, 409, 422].includes(up.status) ? up.status : 400).send({ detail });
    }
    return reply.code(502).send({ detail: failMessage });
  };

  /** Audits a write with its outcome, then relays the answer. */
  const write = async (reply: FastifyReply, staff: StaffSession, action: string, detail: string, up: Upstream, failMessage: string) => {
    const ok = up.status >= 200 && up.status < 300;
    const rejected = up.status >= 400 && up.status < 500;
    const reason = rejected ? ` (${(up.body as { detail?: string } | null)?.detail ?? "rejected"})` : "";
    audit.record(staff, action, detail + reason, ok ? "ok" : rejected ? "rejected" : "failed");
    return relay(reply, up, failMessage);
  };

  const tenantConfig = (s: StaffSession, path = "") => `${config.tenantConfigUrl}/api/v1/tenants/${encodeURIComponent(s.tenant)}${path}`;
  const srp = (s: StaffSession, path: string) => `${config.srpUrl}/api/v1/tenants/${encodeURIComponent(s.tenant)}/srp${path}`;
  const gateway = (path: string) => `${config.supplierGatewayUrl}/api/v1${path}`;

  // --- Staff sign-in ------------------------------------------------------------------

  if (config.mockIdp) {
    // Stands in for each bank's workforce IdP during demos: pick a fictional staff member.
    // Lists each bank's console users who may sign in (not disabled), from tenant config.
    app.get("/auth/mock/staff", async (_req, reply) => {
      const banks = await call(`${config.tenantConfigUrl}/api/v1/tenants`);
      if (banks.status !== 200 || !Array.isArray(banks.body)) return reply.code(502).send({ detail: "Staff sign-in is unavailable right now." });
      return Promise.all((banks.body as Array<{ id: string; displayName: string; status: string }>).filter((b) => b.status === "ACTIVE").map(async (b) => {
        const users = await call(`${config.tenantConfigUrl}/api/v1/tenants/${encodeURIComponent(b.id)}/console-users`);
        const list = users.status === 200 && Array.isArray(users.body) ? (users.body as UpstreamUser[]) : [];
        return {
          id: b.id, displayName: b.displayName,
          staff: list.filter((u) => u.status !== "DISABLED").map((u) => ({ id: u.id, name: u.name, title: u.title ?? "", invited: u.status === "INVITED" })),
        };
      }));
    });

    app.get<{ Querystring: { bank?: string; staff?: string } }>("/auth/mock/login", async (req, reply) => {
      const bank = req.query.bank ?? "";
      const staff = req.query.staff ?? "";
      if (!/^[a-z][a-z0-9-]{1,31}$/.test(bank) || !/^[a-z0-9-]{1,40}$/.test(staff)) {
        return reply.code(404).send({ detail: "Unknown demo bank or staff member" });
      }
      // The bank's IdP has authenticated the person; tenant config says whether they may use the console.
      const base = `${config.tenantConfigUrl}/api/v1/tenants/${bank}`;
      const signedIn = await call(`${base}/console-users/${staff}/sign-in`, { method: "POST" });
      if (signedIn.status === 404) return reply.code(404).send({ detail: "Unknown demo bank or staff member" });
      if (signedIn.status === 403) return reply.code(403).send({ detail: (signedIn.body as { detail?: string } | null)?.detail ?? "Console access is disabled." });
      if (signedIn.status !== 200) return reply.code(502).send({ detail: "Sign-in is unavailable right now." });
      const user = signedIn.body as UpstreamUser;
      const policy = await call(`${base}/console-sign-in-policy`);
      const hours = policy.status === 200 ? Number((policy.body as { sessionHours?: number }).sessionHours) || 8 : 8;
      setSession(reply, {
        tenant: bank, staffId: user.id, name: user.name, title: user.title ?? "", roles: toRoles(user.roles),
        exp: nowSeconds() + Math.min(hours * 3600, STAFF_SESSION_SECONDS * 1.5),
      });
      return reply.redirect(config.appUrl);
    });

    // Stands in for the platform team's own IdP: operators start on the All banks screen.
    app.get("/auth/mock/platform-staff", async () => PLATFORM_STAFF.map(({ id, name, title }) => ({ id, name, title })));

    app.get<{ Querystring: { staff?: string } }>("/auth/mock/platform-login", async (req, reply) => {
      const person = PLATFORM_STAFF.find((s) => s.id === req.query.staff);
      if (!person) return reply.code(404).send({ detail: "Unknown platform staff member" });
      setSession(reply, {
        tenant: "", staffId: person.id, name: person.name, title: person.title, roles: person.roles, platform: true,
        exp: nowSeconds() + STAFF_SESSION_SECONDS,
      });
      return reply.redirect(config.appUrl);
    });
  }

  app.post("/api/logout", async (_req, reply) => {
    reply.clearCookie(STAFF_COOKIE, { path: "/" });
    return { ok: true };
  });

  app.get("/api/me", async (req, reply) => {
    const s = sessionOf(req, reply);
    if (!s) return reply;
    if (!s.tenant) return { staffId: s.staffId, name: s.name, title: s.title, roles: s.roles, platform: s.platform === true, tenant: "", tenantName: "" };
    const current = await fresh(s, reply);
    if (!current) return reply;
    const me = { staffId: current.staffId, name: current.name, title: current.title, roles: current.roles, platform: current.platform === true };
    const tenant = await call(tenantConfig(s));
    const displayName = (tenant.body as { displayName?: string } | null)?.displayName ?? s.tenant;
    return { ...me, tenant: s.tenant, tenantName: displayName };
  });

  // --- Platform team: every bank ------------------------------------------------------------

  interface TenantRow { id: string; displayName: string; status: string }
  interface ExperienceBody {
    branding?: { theme?: string; primaryColor?: string; accentColor?: string; logoUrl?: string | null; pointsName?: string;
      pointsDisplay?: { mode?: string; earnPercent?: string } };
    layout?: { version?: number; widgets?: string[] };
  }

  /** One row per bank: who it is, how it looks, and what it runs. A missing part shows as null, not an error. */
  app.get("/api/platform/tenants", async (req, reply) => {
    const s = platformOf(req, reply);
    if (!s) return reply;
    const list = await call(`${config.tenantConfigUrl}/api/v1/tenants`);
    if (list.status !== 200 || !Array.isArray(list.body)) return relay(reply, list, "The list of banks is unavailable right now.");
    return Promise.all((list.body as TenantRow[]).map(async (t) => {
      const id = encodeURIComponent(t.id);
      const [exp, sup, pol] = await Promise.all([
        call(`${config.tenantConfigUrl}/api/v1/tenants/${id}/experience`),
        call(gateway(`/tenants/${id}/suppliers`)),
        call(`${config.srpUrl}/api/v1/tenants/${id}/srp/policy`),
      ]);
      const e = exp.status === 200 ? (exp.body as ExperienceBody) : null;
      const suppliers = sup.status === 200 && Array.isArray(sup.body) ? (sup.body as Array<{ enabled: boolean }>) : null;
      const last = audit.recent(t.id)[0] ?? null;
      return {
        id: t.id, displayName: t.displayName, status: t.status,
        branding: e?.branding ? {
          theme: e.branding.theme, primaryColor: e.branding.primaryColor, accentColor: e.branding.accentColor,
          logoUrl: e.branding.logoUrl ?? null, pointsName: e.branding.pointsName,
          pointsDisplay: e.branding.pointsDisplay?.mode ?? "OFF_FARE", earnPercent: e.branding.pointsDisplay?.earnPercent ?? null,
        } : null,
        layout: e?.layout ? { version: e.layout.version, widgets: e.layout.widgets?.length ?? 0 } : null,
        suppliers: suppliers ? { enabled: suppliers.filter((x) => x.enabled).length, total: suppliers.length } : null,
        strategy: pol.status === 200 ? (pol.body as { strategy?: string } | null)?.strategy ?? null : null,
        lastChange: last ? { at: last.at, staffName: last.staffName, action: last.action } : null,
      };
    }));
  });

  /** A platform operator opens one bank's console. The bank's audit trail records it. */
  app.post<{ Body: { tenant?: string } }>("/api/platform/enter", async (req, reply) => {
    const s = platformOf(req, reply);
    if (!s) return reply;
    const tenant = req.body?.tenant ?? "";
    if (!/^[a-z][a-z0-9-]{1,31}$/.test(tenant)) return reply.code(400).send({ detail: "Choose a bank." });
    const found = await call(`${config.tenantConfigUrl}/api/v1/tenants/${encodeURIComponent(tenant)}`);
    if (found.status === 404) return reply.code(404).send({ detail: "No such bank." });
    if (found.status !== 200) return reply.code(502).send({ detail: "The bank could not be opened right now." });
    const next: StaffSession = { ...s, tenant };
    setSession(reply, next);
    audit.record(next, "platform.enter", "opened this bank's console", "ok");
    return { tenant, tenantName: (found.body as { displayName?: string } | null)?.displayName ?? tenant };
  });

  app.post("/api/platform/exit", async (req, reply) => {
    const s = platformOf(req, reply);
    if (!s) return reply;
    if (s.tenant) audit.record(s, "platform.exit", "left this bank's console", "ok");
    setSession(reply, { ...s, tenant: "" });
    return { ok: true };
  });

  app.get("/api/audit", async (req, reply) => {
    const s = await readerOf(req, reply);
    if (!s) return reply;
    return audit.recent(s.tenant);
  });

  // --- Theme, branding and home layout --------------------------------------------------

  app.get("/api/experience", async (req, reply) => {
    const s = await readerOf(req, reply);
    if (!s) return reply;
    return relay(reply, await call(tenantConfig(s, "/experience")), "Settings are unavailable right now.");
  });

  app.get("/api/branding", async (req, reply) => {
    const s = await readerOf(req, reply);
    if (!s) return reply;
    return relay(reply, await call(tenantConfig(s, "/branding")), "Settings are unavailable right now.");
  });

  interface BrandingBody {
    theme?: string; primaryColor?: string; accentColor?: string; logoUrl?: string | null;
    headingFont?: string | null; bodyFont?: string | null; pointsName?: string;
    pointsDisplay?: { mode?: string; earnPercent?: string | number };
  }

  app.put<{ Body: BrandingBody }>("/api/branding", async (req, reply) => {
    const s = await withRole(req, reply, "branding", "branding.update");
    if (!s) return reply;
    const b = req.body ?? {};
    const body = {
      theme: b.theme, primaryColor: b.primaryColor, accentColor: b.accentColor, logoUrl: b.logoUrl || null,
      headingFont: b.headingFont || null, bodyFont: b.bodyFont || null, pointsName: b.pointsName,
      // The tenant config service checks the mode and the earn rate (0 to 20%).
      ...(b.pointsDisplay ? { pointsDisplay: { mode: b.pointsDisplay.mode, earnPercent: b.pointsDisplay.earnPercent } } : {}),
    };
    const detail = `theme ${b.theme}, primary ${b.primaryColor}, accent ${b.accentColor}, fonts ${body.headingFont ?? "theme default"} / ${body.bodyFont ?? "theme default"}, points "${b.pointsName}"${b.pointsDisplay ? `, fares show ${b.pointsDisplay.mode === "EARN" ? `points earned at ${b.pointsDisplay.earnPercent}%` : "money off"}` : ""}`;
    return write(reply, s, "branding.update", detail, await call(tenantConfig(s, "/branding"), { method: "PUT", body }),
      "Branding could not be saved right now.");
  });

  app.put<{ Body: { theme?: string; applyPresetLayout?: boolean } }>("/api/theme", async (req, reply) => {
    const s = await withRole(req, reply, "branding", "theme.switch");
    if (!s) return reply;
    const body = { theme: req.body?.theme, applyPresetLayout: req.body?.applyPresetLayout === true };
    const detail = `theme ${body.theme}${body.applyPresetLayout ? " with its starting layout" : ""}`;
    return write(reply, s, "theme.switch", detail, await call(tenantConfig(s, "/theme"), { method: "PUT", body }),
      "Theme could not be changed right now.");
  });

  app.get("/api/layouts", async (req, reply) => {
    const s = await readerOf(req, reply);
    if (!s) return reply;
    return relay(reply, await call(tenantConfig(s, "/layouts")), "Layouts are unavailable right now.");
  });

  app.post<{ Body: { widgets?: string[]; note?: string; activate?: boolean } }>("/api/layouts", async (req, reply) => {
    const s = await withRole(req, reply, "branding", "layout.save");
    if (!s) return reply;
    const widgets = Array.isArray(req.body?.widgets) ? req.body.widgets : [];
    const activate = req.body?.activate !== false;
    const body = { widgets, note: req.body?.note ?? null, activate };
    const detail = `${activate ? "published" : "draft"}: ${widgets.join(", ")}`;
    return write(reply, s, activate ? "layout.publish" : "layout.draft", detail,
      await call(tenantConfig(s, "/layouts"), { method: "POST", body }), "The layout could not be saved right now.");
  });

  app.post<{ Params: { version: string } }>("/api/layouts/:version/activate", async (req, reply) => {
    const s = await withRole(req, reply, "branding", "layout.activate");
    if (!s) return reply;
    const version = Number(req.params.version);
    if (!Number.isInteger(version) || version < 1) return reply.code(400).send({ detail: "Unknown layout version" });
    return write(reply, s, "layout.activate", `version ${version} made live`,
      await call(tenantConfig(s, `/layouts/${version}/activate`), { method: "POST" }), "The layout could not be made live right now.");
  });

  // --- Search results rules ------------------------------------------------------------

  app.get("/api/srp/policy", async (req, reply) => {
    const s = await readerOf(req, reply);
    if (!s) return reply;
    return relay(reply, await call(srp(s, "/policy")), "Search rules are unavailable right now.");
  });

  interface PolicyBody { strategy?: string; markupRules?: unknown[]; promotions?: unknown[] }

  app.put<{ Body: PolicyBody }>("/api/srp/policy", async (req, reply) => {
    const s = await withRole(req, reply, "rules", "rules.publish");
    if (!s) return reply;
    const p = req.body ?? {};
    const detail = `strategy ${p.strategy}, ${p.markupRules?.length ?? 0} markup rules, ${p.promotions?.length ?? 0} promotions`;
    return write(reply, s, "rules.publish", detail, await call(srp(s, "/policy"), { method: "PUT", body: p }),
      "Search rules could not be saved right now.");
  });

  app.post<{ Body: { policy?: unknown; search?: unknown; customer?: unknown } }>("/api/srp/simulate", async (req, reply) => {
    // Simulation changes nothing, but it shows margins, so it needs the rules role.
    const s = await withRole(req, reply, "rules", "rules.simulate");
    if (!s) return reply;
    const body = { policy: req.body?.policy, search: req.body?.search, customer: req.body?.customer ?? null };
    return relay(reply, await call(srp(s, "/simulate"), { method: "POST", body }), "Simulation is unavailable right now.");
  });

  // --- Suppliers -------------------------------------------------------------------------

  interface SupplierInfo { id: string; displayName: string; version: string; fareTypes: string[]; circuit: string }
  interface TenantSupplier { id: string; displayName: string; enabled: boolean; circuit: string }

  app.get("/api/suppliers", async (req, reply) => {
    const s = await readerOf(req, reply);
    if (!s) return reply;
    const [all, mine] = await Promise.all([call(gateway("/suppliers")), call(gateway(`/tenants/${encodeURIComponent(s.tenant)}/suppliers`))]);
    if (mine.status !== 200 || !Array.isArray(mine.body)) return relay(reply, mine, "Suppliers are unavailable right now.");
    const info = new Map(((Array.isArray(all.body) ? all.body : []) as SupplierInfo[]).map((x) => [x.id, x]));
    return (mine.body as TenantSupplier[]).map((t) => ({
      id: t.id, displayName: t.displayName, enabled: t.enabled, circuit: t.circuit,
      version: info.get(t.id)?.version ?? null, fareTypes: info.get(t.id)?.fareTypes ?? [],
    }));
  });

  app.put<{ Params: { id: string }; Body: { enabled?: boolean } }>("/api/suppliers/:id", async (req, reply) => {
    const s = await withRole(req, reply, "suppliers", "supplier.switch");
    if (!s) return reply;
    if (!SUPPLIER_ID.test(req.params.id) || typeof req.body?.enabled !== "boolean") {
      return reply.code(400).send({ detail: "Choose a supplier and on or off." });
    }
    const { id } = req.params;
    const enabled = req.body.enabled;
    return write(reply, s, "supplier.switch", `${id} switched ${enabled ? "on" : "off"}`,
      await call(gateway(`/tenants/${encodeURIComponent(s.tenant)}/suppliers/${id}`), { method: "PUT", body: { enabled } }),
      "The supplier could not be switched right now.");
  });

  // --- Reports ---------------------------------------------------------------------------

  interface ReportParams { days?: string; product?: string }
  const reportQuery = (q: ReportParams) => ({
    days: Number(q.days ?? 30),
    product: (["FLIGHTS", "HOTELS"].includes(q.product ?? "") ? q.product : "ALL") as Product | "ALL",
  });
  /** Live circuit state per supplier, so the report can say how each is doing right now. */
  const healthNow = async (): Promise<Record<string, string>> => {
    const up = await call(gateway("/suppliers"));
    return Object.fromEntries((Array.isArray(up.body) ? up.body as Array<{ id: string; circuit: string }> : []).map((s) => [s.id, s.circuit]));
  };

  app.get<{ Querystring: ReportParams }>("/api/reports/suppliers", async (req, reply) => {
    // Reports show margins, so they need the reports right.
    const s = await withRole(req, reply, "reports", "reports.view");
    if (!s) return reply;
    return supplierReport({ tenants: [s.tenant], ...reportQuery(req.query), now: deps.now(), health: await healthNow() });
  });

  app.get<{ Querystring: ReportParams }>("/api/platform/reports/suppliers", async (req, reply) => {
    const s = platformOf(req, reply);
    if (!s) return reply;
    const list = await call(`${config.tenantConfigUrl}/api/v1/tenants`);
    if (list.status !== 200 || !Array.isArray(list.body)) return relay(reply, list, "Reports are unavailable right now.");
    const tenants = (list.body as Array<{ id: string; status: string }>).filter((t) => t.status === "ACTIVE").map((t) => t.id);
    return supplierReport({ tenants, ...reportQuery(req.query), now: deps.now(), health: await healthNow() });
  });

  // --- Users and rights -------------------------------------------------------------------

  const USER_ID = /^[a-z0-9-]{1,40}$/;
  const upperRoles = (roles: unknown) =>
    (Array.isArray(roles) ? roles : []).map((r) => String(r).toLowerCase()).filter((r) => (ROLES as readonly string[]).includes(r)).map((r) => r.toUpperCase());

  app.get("/api/users", async (req, reply) => {
    const s = await withRole(req, reply, "users", "users.view");
    if (!s) return reply;
    return relay(reply, await call(tenantConfig(s, "/console-users")), "Users are unavailable right now.");
  });

  interface InviteBody { name?: string; email?: string; title?: string; roles?: string[] }

  app.post<{ Body: InviteBody }>("/api/users", async (req, reply) => {
    const s = await withRole(req, reply, "users", "user.invite");
    if (!s) return reply;
    const b = req.body ?? {};
    const body = { name: b.name, email: b.email, title: b.title ?? null, roles: upperRoles(b.roles) };
    return write(reply, s, "user.invite", `${b.name} <${b.email}> with ${body.roles.join(", ").toLowerCase() || "read only"}`,
      await call(tenantConfig(s, "/console-users"), { method: "POST", body }), "The user could not be added right now.");
  });

  interface UpdateBody { roles?: string[]; status?: string; title?: string }

  app.put<{ Params: { id: string }; Body: UpdateBody }>("/api/users/:id", async (req, reply) => {
    const s = await withRole(req, reply, "users", "user.update");
    if (!s) return reply;
    if (!USER_ID.test(req.params.id) || !["ACTIVE", "DISABLED", "INVITED"].includes(req.body?.status ?? "")) {
      return reply.code(400).send({ detail: "Choose a user, their rights and a status." });
    }
    const body = { roles: upperRoles(req.body?.roles), status: req.body!.status as string, title: req.body?.title ?? null,
      // The platform team never counts as "themselves" in the bank's user list.
      actorId: s.platform ? null : s.staffId };
    const detail = `${req.params.id}: ${body.status.toLowerCase()}, rights ${body.roles.join(", ").toLowerCase() || "read only"}`;
    return write(reply, s, body.status === "DISABLED" ? "user.disable" : "user.update", detail,
      await call(tenantConfig(s, `/console-users/${req.params.id}`), { method: "PUT", body }), "The user could not be changed right now.");
  });

  app.get("/api/sign-in-policy", async (req, reply) => {
    const s = await withRole(req, reply, "users", "policy.view");
    if (!s) return reply;
    return relay(reply, await call(tenantConfig(s, "/console-sign-in-policy")), "Sign-in settings are unavailable right now.");
  });

  app.put<{ Body: { sessionHours?: number; mfaRequired?: boolean; emailDomain?: string | null } }>("/api/sign-in-policy", async (req, reply) => {
    const s = await withRole(req, reply, "users", "policy.update");
    if (!s) return reply;
    const body = { sessionHours: req.body?.sessionHours, mfaRequired: req.body?.mfaRequired, emailDomain: req.body?.emailDomain || null };
    const detail = `sessions ${body.sessionHours}h, multi-factor ${body.mfaRequired ? "required" : "not required"}, email domain ${body.emailDomain ?? "any"}`;
    return write(reply, s, "policy.update", detail, await call(tenantConfig(s, "/console-sign-in-policy"), { method: "PUT", body }),
      "Sign-in settings could not be saved right now.");
  });

  app.get("/healthz", async () => ({ status: "UP" }));

  return app;
}
