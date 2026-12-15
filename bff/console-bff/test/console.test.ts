import assert from "node:assert/strict";
import { test } from "node:test";
import { buildApp, CSRF_HEADER } from "../src/app.ts";
import { AuditLog } from "../src/audit.ts";
import { loadConfig } from "../src/config.ts";
import { encodeStaff, type StaffSession } from "../src/staff.ts";

const NOW = 1_800_000_000_000;
const config = loadConfig({});

interface Call { url: string; method: string; body: unknown }
type Responder = (call: Call) => { status: number; body?: unknown } | undefined;

function setup(respond: Responder = () => undefined) {
  const calls: Call[] = [];
  const lines: string[] = [];
  const fakeFetch = (async (url: string | URL | Request, init?: RequestInit) => {
    const call: Call = { url: String(url), method: init?.method ?? "GET", body: init?.body ? JSON.parse(String(init.body)) : undefined };
    calls.push(call);
    const r = respond(call) ?? { status: 200, body: { ok: true } };
    return new Response(r.body === undefined ? null : JSON.stringify(r.body), { status: r.status, headers: { "Content-Type": "application/json" } });
  }) as typeof fetch;
  const audit = new AuditLog(() => NOW, (l) => lines.push(l));
  const app = buildApp({ config, fetch: fakeFetch, now: () => NOW, audit });
  return { app, calls, lines };
}

async function signIn(app: ReturnType<typeof setup>["app"], bank: string, staff: string) {
  const res = await app.inject({ url: `/auth/mock/login?bank=${bank}&staff=${staff}` });
  assert.equal(res.statusCode, 302);
  const c = res.cookies.find((x) => x.name === "tp_staff");
  assert.ok(c, "staff cookie set");
  assert.equal(c.sameSite, "Strict");
  assert.equal(c.httpOnly, true);
  return { cookie: `tp_staff=${c.value}` };
}

const writeHeaders = (cookie: string) => ({ cookie, [CSRF_HEADER]: "1", "content-type": "application/json" });

test("staff sign in to one bank and the console shows who they are", async () => {
  const { app } = setup((c) => (c.url.endsWith("/tenants/aurora") ? { status: 200, body: { id: "aurora", displayName: "Aurora Bank" } } : undefined));
  const { cookie } = await signIn(app, "aurora", "priya");
  const me = await app.inject({ url: "/api/me", headers: { cookie } });
  assert.equal(me.statusCode, 200);
  assert.deepEqual(me.json(), {
    tenant: "aurora", tenantName: "Aurora Bank", staffId: "priya", name: "Priya Menon", title: "Digital products admin",
    roles: ["branding", "rules", "suppliers"], platform: false,
  });
});

test("unknown staff, no session, expired or forged sessions are refused", async () => {
  const { app } = setup();
  assert.equal((await app.inject({ url: "/auth/mock/login?bank=aurora&staff=neha" })).statusCode, 404);
  assert.equal((await app.inject({ url: "/api/branding" })).statusCode, 401);
  const expired: StaffSession = { tenant: "aurora", staffId: "priya", name: "P", title: "t", roles: ["branding"], exp: NOW / 1000 - 1 };
  assert.equal((await app.inject({ url: "/api/branding", headers: { cookie: `tp_staff=${encodeStaff(expired, config.sessionSecret)}` } })).statusCode, 401);
  const forged = encodeStaff({ ...expired, exp: NOW / 1000 + 60 }, "someone-elses-secret");
  assert.equal((await app.inject({ url: "/api/branding", headers: { cookie: `tp_staff=${forged}` } })).statusCode, 401);
});

test("the tenant always comes from the session, never from the request", async () => {
  const { app, calls } = setup();
  const { cookie } = await signIn(app, "meridian", "neha");
  await app.inject({ url: "/api/branding?tenant=aurora", headers: { cookie } });
  await app.inject({
    method: "PUT", url: "/api/branding", headers: writeHeaders(cookie),
    payload: { tenant: "aurora", theme: "CLASSIC", primaryColor: "#0F6B53", accentColor: "#7FD1B0", pointsName: "Meridian Miles",
      pointsDisplay: { mode: "EARN", earnPercent: "3", extra: "x" } },
  });
  await app.inject({ method: "PUT", url: "/api/srp/policy", headers: writeHeaders(cookie), payload: { strategy: "BALANCED" } });
  await app.inject({ method: "PUT", url: "/api/suppliers/kestrel", headers: writeHeaders(cookie), payload: { enabled: false } });
  assert.ok(calls.length >= 4);
  for (const c of calls) assert.match(c.url, /\/tenants\/meridian[/]/, c.url);
  const branding = calls.find((c) => c.method === "PUT" && c.url.endsWith("/branding"))!;
  assert.equal((branding.body as Record<string, unknown>).tenant, undefined, "unknown fields are not forwarded");
  assert.deepEqual((branding.body as Record<string, unknown>).pointsDisplay, { mode: "EARN", earnPercent: "3" });
});

test("writes need the matching role, and refusals are audited", async () => {
  const { app, calls, lines } = setup();
  const { cookie } = await signIn(app, "aurora", "rahul"); // marketing: branding only
  const rules = await app.inject({ method: "PUT", url: "/api/srp/policy", headers: writeHeaders(cookie), payload: { strategy: "MARGIN_FIRST" } });
  assert.equal(rules.statusCode, 403);
  const sim = await app.inject({ method: "POST", url: "/api/srp/simulate", headers: writeHeaders(cookie), payload: {} });
  assert.equal(sim.statusCode, 403, "simulation shows margins, so it needs the rules role");
  const sup = await app.inject({ method: "PUT", url: "/api/suppliers/kestrel", headers: writeHeaders(cookie), payload: { enabled: false } });
  assert.equal(sup.statusCode, 403);
  assert.equal(calls.filter((c) => c.method !== "GET").length, 0, "nothing reached the services");
  const audit = (await app.inject({ url: "/api/audit", headers: { cookie } })).json() as Array<{ outcome: string; action: string }>;
  assert.deepEqual(audit.map((a) => a.outcome), ["rejected", "rejected", "rejected"]);
  assert.equal(lines.length, 3);
  assert.equal(JSON.parse(lines[0]!).type, "console.audit");

  const viewer = await signIn(app, "saffron", "dev");
  const layout = await app.inject({ method: "POST", url: "/api/layouts", headers: writeHeaders(viewer.cookie), payload: { widgets: ["SEARCH"] } });
  assert.equal(layout.statusCode, 403);
  assert.equal((await app.inject({ url: "/api/layouts", headers: { cookie: viewer.cookie } })).statusCode, 200, "read-only staff can still look");
});

test("writes without the console header are refused (CSRF)", async () => {
  const { app, calls } = setup();
  const { cookie } = await signIn(app, "aurora", "priya");
  const res = await app.inject({ method: "PUT", url: "/api/suppliers/kestrel", headers: { cookie, "content-type": "application/json" }, payload: { enabled: false } });
  assert.equal(res.statusCode, 403);
  assert.equal(calls.length, 0);
});

test("upstream validation messages reach the console and are audited as rejected", async () => {
  const { app } = setup((c) =>
    c.method === "PUT" ? { status: 400, body: { detail: "Primary colour #FFE066 is too light for white text" } } : undefined,
  );
  const { cookie } = await signIn(app, "aurora", "priya");
  const res = await app.inject({
    method: "PUT", url: "/api/branding", headers: writeHeaders(cookie),
    payload: { theme: "VIVID", primaryColor: "#FFE066", accentColor: "#111111", pointsName: "Aurora Points" },
  });
  assert.equal(res.statusCode, 400);
  assert.match(res.json().detail, /too light/);
  const [entry] = (await app.inject({ url: "/api/audit", headers: { cookie } })).json() as Array<{ outcome: string; detail: string }>;
  assert.equal(entry!.outcome, "rejected");
  assert.match(entry!.detail, /too light/);
});

test("upstream outages become a plain 502", async () => {
  const { app } = setup(() => ({ status: 500, body: { detail: "stack trace, internal host names" } }));
  const { cookie } = await signIn(app, "aurora", "priya");
  const res = await app.inject({ url: "/api/srp/policy", headers: { cookie } });
  assert.equal(res.statusCode, 502);
  assert.doesNotMatch(res.body, /stack trace/);
});

test("layouts publish, save as draft and roll back", async () => {
  const { app, calls } = setup();
  const { cookie } = await signIn(app, "aurora", "priya");
  await app.inject({ method: "POST", url: "/api/layouts", headers: writeHeaders(cookie), payload: { widgets: ["GREET", "SEARCH"] } });
  await app.inject({ method: "POST", url: "/api/layouts", headers: writeHeaders(cookie), payload: { widgets: ["SEARCH"], activate: false } });
  const bad = await app.inject({ method: "POST", url: "/api/layouts/abc/activate", headers: writeHeaders(cookie) });
  assert.equal(bad.statusCode, 400);
  const live = await app.inject({ method: "POST", url: "/api/layouts/3/activate", headers: { cookie, [CSRF_HEADER]: "1" } });
  assert.equal(live.statusCode, 200);
  const posts = calls.filter((c) => c.method === "POST");
  assert.deepEqual(posts.map((c) => (c.body as { activate?: boolean } | undefined)?.activate), [true, false, undefined]);
  assert.ok(posts[2]!.url.endsWith("/tenants/aurora/layouts/3/activate"));
});

test("suppliers merge the bank's switches with deployment details", async () => {
  const { app } = setup((c) => {
    if (c.url.endsWith("/api/v1/suppliers")) return { status: 200, body: [{ id: "kestrel", displayName: "Kestrel", version: "1.2.0", fareTypes: ["PUBLISHED"], circuit: "CLOSED" }] };
    if (c.url.endsWith("/tenants/aurora/suppliers")) return { status: 200, body: [{ id: "kestrel", displayName: "Kestrel", enabled: true, circuit: "CLOSED" }] };
    return undefined;
  });
  const { cookie } = await signIn(app, "aurora", "priya");
  const res = await app.inject({ url: "/api/suppliers", headers: { cookie } });
  assert.deepEqual(res.json(), [{ id: "kestrel", displayName: "Kestrel", enabled: true, circuit: "CLOSED", version: "1.2.0", fareTypes: ["PUBLISHED"] }]);
  const bad = await app.inject({ method: "PUT", url: "/api/suppliers/..%2Fadmin", headers: writeHeaders(cookie), payload: { enabled: true } });
  assert.equal(bad.statusCode, 400);
});

test("mock staff sign-in can be switched off", async () => {
  const app = buildApp({ config: { ...config, mockIdp: false }, fetch: globalThis.fetch, now: () => NOW });
  assert.equal((await app.inject({ url: "/auth/mock/login?bank=aurora&staff=priya" })).statusCode, 404);
});

// --- Platform team ---------------------------------------------------------------------------

const BANKS = [
  { id: "aurora", displayName: "Aurora Bank", status: "ACTIVE" },
  { id: "meridian", displayName: "Meridian Bank", status: "ACTIVE" },
];

const platformUpstream: Responder = (c) => {
  if (c.url.endsWith("/api/v1/tenants")) return { status: 200, body: BANKS };
  const bank = BANKS.find((b) => c.url.endsWith(`/tenants/${b.id}`));
  if (bank) return { status: 200, body: bank };
  if (c.url.endsWith("/tenants/nobank")) return { status: 404, body: { detail: "No tenant" } };
  if (c.url.endsWith("/experience")) {
    return { status: 200, body: { branding: { theme: "CLASSIC", primaryColor: "#0F6B53", accentColor: "#7FD1B0", pointsName: "Miles",
      pointsDisplay: { mode: "EARN", earnPercent: "3" } }, layout: { version: 2, widgets: ["SEARCH", "OFFER"] } } };
  }
  if (c.url.includes("/suppliers")) return { status: 200, body: [{ enabled: true }, { enabled: false }, { enabled: true }] };
  if (c.url.endsWith("/srp/policy")) return c.url.includes("/meridian/") ? { status: 503 } : { status: 200, body: { strategy: "BALANCED" } };
  return undefined;
};

async function platformSignIn(app: ReturnType<typeof setup>["app"]) {
  const res = await app.inject({ url: "/auth/mock/platform-login?staff=arun" });
  assert.equal(res.statusCode, 302);
  return `tp_staff=${res.cookies.find((x) => x.name === "tp_staff")!.value}`;
}

const cookieOf = (res: { cookies: Array<{ name: string; value: string }> }) => `tp_staff=${res.cookies.find((x) => x.name === "tp_staff")!.value}`;

test("a platform operator starts on all banks, with a summary of each", async () => {
  const { app } = setup(platformUpstream);
  const cookie = await platformSignIn(app);
  const me = (await app.inject({ url: "/api/me", headers: { cookie } })).json();
  assert.equal(me.platform, true);
  assert.equal(me.tenant, "");
  // Bank pages need a bank first.
  assert.equal((await app.inject({ url: "/api/experience", headers: { cookie } })).statusCode, 409);
  const res = await app.inject({ url: "/api/platform/tenants", headers: { cookie } });
  assert.equal(res.statusCode, 200);
  const rows = res.json();
  assert.deepEqual(rows.map((r: { id: string }) => r.id), ["aurora", "meridian"]);
  assert.deepEqual(rows[0].suppliers, { enabled: 2, total: 3 });
  assert.equal(rows[0].strategy, "BALANCED");
  assert.equal(rows[0].branding.pointsDisplay, "EARN");
  assert.equal(rows[0].layout.widgets, 2);
  // One part down shows as missing, not as a failed page.
  assert.equal(rows[1].strategy, null);
});

test("a platform operator opens a bank, which that bank's audit trail records, and goes back", async () => {
  const { app, calls } = setup(platformUpstream);
  const cookie = await platformSignIn(app);
  assert.equal((await app.inject({ method: "POST", url: "/api/platform/enter", headers: writeHeaders(cookie), payload: { tenant: "nobank" } })).statusCode, 404);
  assert.equal((await app.inject({ method: "POST", url: "/api/platform/enter", headers: writeHeaders(cookie), payload: { tenant: "../x" } })).statusCode, 400);
  const entered = await app.inject({ method: "POST", url: "/api/platform/enter", headers: writeHeaders(cookie), payload: { tenant: "meridian" } });
  assert.equal(entered.statusCode, 200);
  const inBank = cookieOf(entered);
  assert.equal((await app.inject({ url: "/api/me", headers: { cookie: inBank } })).json().tenantName, "Meridian Bank");
  await app.inject({ method: "PUT", url: "/api/suppliers/kestrel", headers: writeHeaders(inBank), payload: { enabled: false } });
  assert.match(calls.at(-1)!.url, /\/tenants\/meridian\/suppliers\/kestrel$/);
  const trail = (await app.inject({ url: "/api/audit", headers: { cookie: inBank } })).json();
  assert.deepEqual(trail.map((e: { action: string }) => e.action), ["supplier.switch", "platform.enter"]);
  assert.equal(trail[0].staffName, "Arun Verma (platform team)");
  const left = await app.inject({ method: "POST", url: "/api/platform/exit", headers: { cookie: inBank, [CSRF_HEADER]: "1" } });
  assert.equal(left.statusCode, 200);
  assert.equal((await app.inject({ url: "/api/me", headers: { cookie: cookieOf(left) } })).json().tenant, "");
});

test("bank staff cannot list banks or switch bank", async () => {
  const { app } = setup(platformUpstream);
  const { cookie } = await signIn(app, "aurora", "priya");
  assert.equal((await app.inject({ url: "/api/platform/tenants", headers: { cookie } })).statusCode, 403);
  assert.equal((await app.inject({ method: "POST", url: "/api/platform/enter", headers: writeHeaders(cookie), payload: { tenant: "meridian" } })).statusCode, 403);
  assert.equal((await app.inject({ method: "POST", url: "/api/platform/enter", headers: { cookie }, payload: { tenant: "meridian" } })).statusCode, 403);
  assert.equal((await app.inject({ url: "/auth/mock/platform-login?staff=priya" })).statusCode, 404);
});
