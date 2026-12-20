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

test("bookings are made for the session's customer, whatever the browser sends", async () => {
  const { app, calls } = setup();
  const cookie = cookieFrom(await signIn(app));
  await app.inject({
    method: "POST",
    url: "/api/bookings",
    headers: { cookie },
    payload: {
      offerRef: "abc", search: { origin: "DEL", destination: "BOM", departureDate: "2027-01-15", adults: 1 },
      expectedPrice: 5400, pointsToUse: 1000, payment: { type: "UPI", token: "v@okmeridian" },
      travellers: [], contact: {}, customer: { ref: "aur-1001", segment: "INFINITE" },
    },
  });
  const call = calls.at(-1)!;
  assert.match(call.url, /:8084\/api\/v1\/bookings$/);
  assert.equal((call.init!.headers as Record<string, string>)["X-Tenant-Id"], "meridian");
  const sent = JSON.parse(String(call.init!.body));
  assert.deepEqual(sent.customer, { ref: "mer-2002", segment: "PRIVATE", eligibleFareTypes: ["SENIOR_CITIZEN"] });
  assert.equal(sent.pointsToUse, 1000);
  assert.equal("returnOfferRef" in sent, false);
});

test("a round trip passes the return flight to the booking service", async () => {
  const { app, calls } = setup();
  const cookie = cookieFrom(await signIn(app));
  const returnSearch = { origin: "BOM", destination: "DEL", departureDate: "2027-01-19", adults: 1 };
  await app.inject({
    method: "POST", url: "/api/bookings", headers: { cookie },
    payload: {
      offerRef: "abc", search: { origin: "DEL", destination: "BOM", departureDate: "2027-01-15", adults: 1 },
      expectedPrice: 5400, payment: { type: "UPI", token: "v@okmeridian" }, travellers: [], contact: {},
      returnOfferRef: "xyz", returnSearch, returnExpectedPrice: 4800,
    },
  });
  const sent = JSON.parse(String(calls.at(-1)!.init!.body));
  assert.equal(sent.returnOfferRef, "xyz");
  assert.deepEqual(sent.returnSearch, returnSearch);
  assert.equal(sent.returnExpectedPrice, 4800);
});

test("hotel search returns demo stays priced for the nights and guests", async () => {
  const { app } = setup();
  const cookie = cookieFrom(await signIn(app));
  const res = await app.inject({
    method: "POST", url: "/api/hotels/search", headers: { cookie },
    payload: { city: "BOM", checkIn: "2027-01-12", checkOut: "2027-01-15", guests: 3 },
  });
  assert.equal(res.statusCode, 200);
  const { hotels } = res.json();
  assert.equal(hotels.length, 4);
  assert.equal(hotels[0].nights, 3);
  // Three guests need two rooms: twice the one-room rate, times three nights.
  assert.equal(Number(hotels[0].total.amount), Number(hotels[0].perNight.amount) * 3);
  assert.equal(Number(hotels[0].perNight.amount), 9800 * 2);
  const bad = await app.inject({
    method: "POST", url: "/api/hotels/search", headers: { cookie },
    payload: { city: "BOM", checkIn: "2027-01-15", checkOut: "2027-01-15", guests: 1 },
  });
  assert.equal(bad.statusCode, 400);
  assert.equal((await app.inject({ method: "POST", url: "/api/hotels/search", payload: {} })).statusCode, 401);
});

test("a booking and trips are read as the session's customer only", async () => {
  const { app, calls } = setup();
  const cookie = cookieFrom(await signIn(app));
  await app.inject({ url: "/api/bookings/BKABCD2345", headers: { cookie } });
  assert.match(calls.at(-1)!.url, /\/api\/v1\/bookings\/BKABCD2345\?customerRef=mer-2002$/);
  assert.equal((await app.inject({ url: "/api/bookings/..%2Fadmin", headers: { cookie } })).statusCode, 404);
  await app.inject({ url: "/api/trips", headers: { cookie } });
  assert.match(calls.at(-1)!.url, /\/api\/v1\/customers\/mer-2002\/bookings$/);
});

test("the checkout quote hides net price, margin and supplier", async () => {
  const calls: Call[] = [];
  const quote = {
    offerRef: "r", supplierId: "mock-airhub", offerId: "o", segments: [], fareFamily: "Saver", fareType: "PUBLISHED",
    refundable: false, checkedBaggageKg: 15, seatsLeft: 4, expiresAt: "2027-01-15T10:00:00Z",
    net: { amount: "5000.00", currency: "INR" }, markup: { amount: "300.00", currency: "INR" },
    gross: { amount: "5300", currency: "INR" }, discount: { amount: "300", currency: "INR" }, promotion: "₹300 off",
    sell: { amount: "5000", currency: "INR" }, margin: { amount: "300.00", currency: "INR" },
  };
  const fakeFetch = (async (url: string | URL | Request, init?: RequestInit) => {
    calls.push({ url: String(url), init });
    return new Response(JSON.stringify(quote), { status: 200, headers: { "Content-Type": "application/json" } });
  }) as typeof fetch;
  const app = buildApp({ config, fetch: fakeFetch, now: () => NOW });
  const cookie = cookieFrom(await signIn(app));
  const res = await app.inject({ method: "POST", url: "/api/flights/quote", headers: { cookie }, payload: { offerRef: "r", search: {} } });
  const body = res.json();
  assert.equal(body.price.amount, "5000");
  assert.equal(body.strikePrice.amount, "5300");
  for (const hidden of ["net", "markup", "margin", "supplierId", "offerId", "gross", "discount"]) assert.equal(hidden in body, false, hidden);
});

test("the session carries the profile the bank shared, for prefilling checkout", async () => {
  const { app } = setup();
  const res = await app.inject({ url: "/sso/mock/login?bank=saffron&persona=arjun" });
  const handoff = await app.inject({ url: res.headers.location as string });
  const me = await app.inject({ url: "/api/session", headers: { cookie: cookieFrom(handoff) } });
  assert.equal(me.json().profile.lastName, "Singh");
});

test("a hand-off naming an inherited key as its bank is refused, not a server error", async () => {
  const { app } = setup();
  for (const bank of ["constructor", "__proto__", "toString"]) {
    const res = await signIn(app, bank, "any-secret");
    assert.equal(res.statusCode, 401, bank);
  }
  assert.equal((await app.inject({ url: "/sso/mock/login?bank=constructor" })).statusCode, 404);
});

test("a platform service that cannot be reached is a friendly 502", async () => {
  const down = (async () => { throw new TypeError("fetch failed"); }) as typeof fetch;
  const app = buildApp({ config, fetch: down, now: () => NOW });
  const cookie = cookieFrom(await signIn(app));
  const res = await app.inject({ method: "POST", url: "/api/flights/results", headers: { cookie },
    payload: { origin: "DEL", destination: "BOM", departureDate: "2027-01-03" } });
  assert.equal(res.statusCode, 502);
  assert.match(res.json().detail, /unavailable/);
  assert.equal((await app.inject({ method: "POST", url: "/api/bookings", headers: { cookie, "content-type": "application/json" }, payload: "{bad" })).statusCode, 400);
});
