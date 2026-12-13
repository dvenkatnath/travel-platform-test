import assert from "node:assert/strict";
import { test } from "node:test";
import { buildApp } from "../src/app.ts";
import { loadConfig } from "../src/config.ts";
import { issueHandoff } from "../src/handoff.ts";

const NOW = 1_800_000_000_000;
const config = loadConfig({});

interface Call { url: string; init: RequestInit | undefined }

function setup() {
  const calls: Call[] = [];
  const fakeFetch = (async (url: string | URL | Request, init?: RequestInit) => {
    calls.push({ url: String(url), init });
    return new Response(JSON.stringify({ ok: true, url: String(url) }), { status: 200, headers: { "Content-Type": "application/json" } });
  }) as typeof fetch;
  const app = buildApp({ config, fetch: fakeFetch, now: () => NOW });
  return { app, calls };
}

const claims = { bank: "meridian", sub: "mer-2002", firstName: "Vikram", segment: "PRIVATE", eligibleFareTypes: ["SENIOR_CITIZEN"], pointsBalance: 96000 };

async function signIn(app: ReturnType<typeof setup>["app"], bank = "meridian", secret = config.bankSecrets.meridian!) {
  const token = issueHandoff({ ...claims, bank, exp: NOW / 1000 + 60 }, secret);
  return app.inject({ method: "GET", url: `/sso/handoff?token=${encodeURIComponent(token)}` });
}

const cookieFrom = (res: { cookies: Array<{ name: string; value: string }> }) => {
  const c = res.cookies.find((x) => x.name === "tp_session");
  assert.ok(c, "session cookie set");
  return `tp_session=${c.value}`;
};

test("a valid bank hand-off creates a session and redirects into the app", async () => {
  const { app } = setup();
  const res = await signIn(app);
  assert.equal(res.statusCode, 302);
  const me = await app.inject({ method: "GET", url: "/api/session", headers: { cookie: cookieFrom(res) } });
  assert.equal(me.json().firstName, "Vikram");
  assert.equal(me.json().tenant, "meridian");
});

test("a token signed with another bank's secret is refused", async () => {
  const { app } = setup();
  const res = await signIn(app, "meridian", config.bankSecrets.aurora!);
  assert.equal(res.statusCode, 401);
});

test("expired and tampered tokens are refused", async () => {
  const { app } = setup();
  const expired = issueHandoff({ ...claims, exp: NOW / 1000 - 1 }, config.bankSecrets.meridian!);
  assert.equal((await app.inject({ url: `/sso/handoff?token=${expired}` })).statusCode, 401);
  const good = issueHandoff({ ...claims, exp: NOW / 1000 + 60 }, config.bankSecrets.meridian!);
  const [, sig] = good.split(".");
  const forged = Buffer.from(JSON.stringify({ ...claims, bank: "aurora", exp: NOW / 1000 + 60 })).toString("base64url") + "." + sig;
  assert.equal((await app.inject({ url: `/sso/handoff?token=${forged}` })).statusCode, 401);
});

test("API calls without a session get 401", async () => {
  const { app } = setup();
  assert.equal((await app.inject({ url: "/api/experience" })).statusCode, 401);
  const forgedCookie = "tp_session=eyJ0ZW5hbnQiOiJhdXJvcmEifQ.bad";
  assert.equal((await app.inject({ url: "/api/session", headers: { cookie: forgedCookie } })).statusCode, 401);
});

test("results use the session's bank and customer context, never the browser's", async () => {
  const { app, calls } = setup();
  const cookie = cookieFrom(await signIn(app));
  await app.inject({
    method: "POST",
    url: "/api/flights/results",
    headers: { cookie, "x-tenant-id": "aurora" },
    payload: { origin: "DEL", destination: "BOM", departureDate: "2027-01-15", adults: 1, tenant: "aurora", segment: "INFINITE" },
  });
  const call = calls.at(-1)!;
  assert.match(call.url, /\/api\/v1\/flights\/results$/);
  assert.equal((call.init!.headers as Record<string, string>)["X-Tenant-Id"], "meridian");
  const sent = JSON.parse(String(call.init!.body));
  assert.deepEqual(sent.customer, { segment: "PRIVATE", eligibleFareTypes: ["SENIOR_CITIZEN"] });
  assert.equal(sent.sort, "RECOMMENDED");
});

test("experience is fetched for the session's bank", async () => {
  const { app, calls } = setup();
  const cookie = cookieFrom(await signIn(app));
  const res = await app.inject({ url: "/api/experience", headers: { cookie } });
  assert.equal(res.statusCode, 200);
  assert.match(calls.at(-1)!.url, /\/tenants\/meridian\/experience$/);
});

test("the mock bank login hands off a chosen persona", async () => {
  const { app } = setup();
  const res = await app.inject({ url: "/sso/mock/login?bank=aurora&persona=kabir" });
  assert.equal(res.statusCode, 302);
  const handoff = await app.inject({ url: res.headers.location as string });
  const me = await app.inject({ url: "/api/session", headers: { cookie: cookieFrom(handoff) } });
  assert.equal(me.json().firstName, "Kabir");
  assert.deepEqual(me.json().eligibleFareTypes, ["STUDENT"]);
});
