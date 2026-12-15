import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { App } from "../App";
import { contrastWithWhite, previewExperience } from "../brand";
import { Preview } from "../components/Preview";
import { BrandingPage } from "../pages/BrandingPage";
import { LayoutPage } from "../pages/LayoutPage";
import { insightsFor, ReportsPage } from "../pages/ReportsPage";
import { RulesPage } from "../pages/RulesPage";
import { SuppliersPage } from "../pages/SuppliersPage";
import type { Me, SupplierReport } from "../api";
import { UsersPage } from "../pages/UsersPage";
import { experience, layouts, me, mockFetch, policy, simulation, suppliers } from "./fixtures";

afterEach(() => { cleanup(); vi.unstubAllGlobals(); window.location.hash = ""; });

const noop = () => {};

describe("sign-in and shell", () => {
  it("shows the demo banks' staff when nobody is signed in", async () => {
    mockFetch({
      "GET /api/me": () => ({ status: 401, body: { detail: "Please sign in" } }),
      "GET /auth/mock/staff": () => ({ body: [{ id: "aurora", displayName: "Aurora Bank", staff: [{ id: "priya", name: "Priya Menon", title: "Admin" }] }] }),
    });
    render(<App />);
    const link = await screen.findByRole("link", { name: /Priya Menon/ });
    expect(link.getAttribute("href")).toBe("/auth/mock/login?bank=aurora&staff=priya");
  });

  it("shows the signed-in bank and the console pages", async () => {
    window.location.hash = "#suppliers";
    mockFetch({ "GET /api/me": () => ({ body: me() }), "GET /api/suppliers": () => ({ body: suppliers() }) });
    render(<App />);
    expect((await screen.findByTestId("tenant")).textContent).toBe("Tenant: Aurora Bank");
    expect(screen.getByRole("link", { name: "Suppliers" }).getAttribute("aria-current")).toBe("page");
    expect(await screen.findByText("Mock flights A")).toBeTruthy();
  });
});

describe("platform team", () => {
  const platformMe = (tenant = "", tenantName = "") => ({ ...me(), tenant, tenantName, staffId: "arun", name: "Arun Verma", title: "Platform operations", platform: true });
  const tenants = () => [
    { id: "aurora", displayName: "Aurora Bank", status: "ACTIVE",
      branding: { theme: "PREMIUM", primaryColor: "#1E3A8A", accentColor: "#D4B57A", logoUrl: null, pointsName: "Aurora Points", pointsDisplay: "OFF_FARE", earnPercent: "2" },
      layout: { version: 2, widgets: 5 }, suppliers: { enabled: 3, total: 3 }, strategy: "BALANCED",
      lastChange: { at: "2026-12-15T09:00:00Z", staffName: "Priya Menon", action: "branding.update" } },
    { id: "meridian", displayName: "Meridian Bank", status: "ACTIVE",
      branding: { theme: "CLASSIC", primaryColor: "#0F6B53", accentColor: "#7FD1B0", logoUrl: null, pointsName: "Meridian Miles", pointsDisplay: "EARN", earnPercent: "3" },
      layout: { version: 2, widgets: 5 }, suppliers: null, strategy: "MARGIN_FIRST", lastChange: null },
  ];

  it("lists every bank with what it runs, and opens the chosen one", async () => {
    let current = platformMe();
    const seen = mockFetch({
      "GET /api/me": () => ({ body: current }),
      "GET /api/platform/tenants": () => ({ body: tenants() }),
      "POST /api/platform/enter": (b) => { current = platformMe("meridian", "Meridian Bank"); return { body: { tenant: (b as { tenant: string }).tenant, tenantName: "Meridian Bank" } }; },
      "GET /api/experience": () => ({ body: experience() }),
    });
    render(<App />);
    const meridian = await screen.findByRole("region", { name: "Meridian Bank" });
    expect(within(meridian).getByText("Meridian Miles · shown as earned (3%)")).toBeTruthy();
    expect(within(meridian).getByText("Best margin")).toBeTruthy();
    expect(within(meridian).getByText("Unavailable")).toBeTruthy();
    expect(within(screen.getByRole("region", { name: "Aurora Bank" })).getByText(/Priya Menon/)).toBeTruthy();
    fireEvent.change(screen.getByPlaceholderText("Name or id"), { target: { value: "merid" } });
    expect(screen.queryByRole("region", { name: "Aurora Bank" })).toBeNull();
    fireEvent.click(within(meridian).getByRole("button", { name: "Manage Meridian Bank" }));
    expect((await screen.findByRole("status")).textContent).toContain("You are managing Meridian Bank as the platform team");
    expect(seen.find((s) => s.url === "/api/platform/enter")?.body).toEqual({ tenant: "meridian" });
    expect(screen.getByTestId("tenant").textContent).toBe("Tenant: Meridian Bank");
  });

  it("goes back to all banks from inside a bank", async () => {
    let current = platformMe("aurora", "Aurora Bank");
    mockFetch({
      "GET /api/me": () => ({ body: current }),
      "GET /api/experience": () => ({ body: experience() }),
      "POST /api/platform/exit": () => { current = platformMe(); return { body: { ok: true } }; },
      "GET /api/platform/tenants": () => ({ body: tenants() }),
    });
    render(<App />);
    fireEvent.click(await screen.findByRole("button", { name: "Back to all banks" }));
    expect(await screen.findByRole("heading", { name: "All banks" })).toBeTruthy();
  });

  it("offers the platform team on the demo sign-in", async () => {
    mockFetch({
      "GET /api/me": () => ({ status: 401, body: { detail: "Please sign in" } }),
      "GET /auth/mock/staff": () => ({ body: [] }),
      "GET /auth/mock/platform-staff": () => ({ body: [{ id: "arun", name: "Arun Verma", title: "Platform operations" }] }),
    });
    render(<App />);
    expect((await screen.findByRole("link", { name: /Arun Verma/ })).getAttribute("href")).toBe("/auth/mock/platform-login?staff=arun");
  });
});

describe("users and rights", () => {
  const users = () => [
    { id: "priya", name: "Priya Menon", email: "priya.menon@aurorabank.example", title: "Admin", roles: ["BRANDING", "REPORTS", "RULES", "SUPPLIERS", "USERS"],
      status: "ACTIVE", createdAt: "2026-12-13T08:00:00Z", lastSignInAt: "2026-12-15T09:00:00Z" },
    { id: "rahul", name: "Rahul Iyer", email: "rahul.iyer@aurorabank.example", title: "Marketing", roles: ["BRANDING"],
      status: "ACTIVE", createdAt: "2026-12-13T08:00:00Z", lastSignInAt: null },
  ];
  const policy = { sessionHours: 8, mfaRequired: true, emailDomain: "aurorabank.example" };
  const admin = { ...me(), roles: ["branding", "rules", "suppliers", "users", "reports"] as Me["roles"], staffId: "priya" };

  it("changes a user's rights and disables another, but never offers to disable yourself", async () => {
    const seen = mockFetch({
      "GET /api/users": () => ({ body: users() }),
      "GET /api/sign-in-policy": () => ({ body: policy }),
      "PUT /api/users/rahul": (b) => ({ body: b }),
    });
    render(<UsersPage me={admin} onSignedOut={noop} />);
    const rahul = await screen.findByRole("group", { name: "Rights for Rahul Iyer" });
    fireEvent.click(within(rahul).getByLabelText("Reports"));
    const row = rahul.closest("tr")!;
    fireEvent.click(within(row as HTMLElement).getByRole("button", { name: "Save rights" }));
    await screen.findByText(/rights are updated/);
    expect(seen.find((s) => s.method === "PUT")?.body).toEqual({ roles: ["branding", "reports"], status: "ACTIVE", title: "Marketing" });
    const priyaRow = screen.getByRole("group", { name: "Rights for Priya Menon" }).closest("tr") as HTMLElement;
    expect(within(priyaRow).queryByRole("button", { name: "Disable" })).toBeNull();
    expect(within(priyaRow).getByText("You")).toBeTruthy();
  });

  it("invites only work emails at the bank's domain", async () => {
    const seen = mockFetch({
      "GET /api/users": () => ({ body: users() }),
      "GET /api/sign-in-policy": () => ({ body: policy }),
      "POST /api/users": (b) => ({ status: 201, body: b }),
    });
    render(<UsersPage me={admin} onSignedOut={noop} />);
    fireEvent.change(await screen.findByLabelText("Full name"), { target: { value: "Ira Das" } });
    fireEvent.change(screen.getByLabelText("Work email"), { target: { value: "ira@gmail.com" } });
    expect(screen.getByRole("alert").textContent).toContain("@aurorabank.example");
    expect((screen.getByRole("button", { name: "Add user" }) as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(screen.getByLabelText("Work email"), { target: { value: "ira.das@aurorabank.example" } });
    fireEvent.click(screen.getByRole("button", { name: "Add user" }));
    await screen.findByText(/is invited/);
    expect(seen.find((s) => s.method === "POST")?.body).toEqual({ name: "Ira Das", email: "ira.das@aurorabank.example", title: "", roles: ["reports"] });
  });

  it("is closed to people without the users right", () => {
    render(<UsersPage me={me(["branding"])} onSignedOut={noop} />);
    expect(screen.getByRole("note").textContent).toContain("Only people with the Users right");
  });
});

describe("supplier reports", () => {
  const score = (id: string, name: string, over: Partial<SupplierReport["suppliers"][number]> = {}) => ({
    id, name, product: "FLIGHTS" as const, bookings: 100, value: 600000, margin: 24000, marginPct: 4, share: 50, valueChangePct: 5,
    uptimePct: 99.95, p50Ms: 400, p95Ms: 1100, errorPct: 0.4, confirmPct: 99.2, confirmSeconds: 9, priceChangePct: 2, lookToBook: 40, healthNow: "CLOSED", ...over,
  });
  const report = (days: number): SupplierReport => ({
    demoData: true, note: "Demo data: a generated history.", period: { days, from: "2026-12-08", to: "2026-12-14" }, product: "ALL",
    totals: { bookings: 200, value: 12_500_000, margin: 52000, marginPct: 4.16, avgValue: 6000, conversionPct: 2.1, failedPct: 5,
      valueChangePct: 10, bookingsChangePct: -3.5, marginChangePct: 8, pointsValuePct: 21 },
    daily: [{ date: "2026-12-13", bookings: 90, value: 540000, margin: 23000 }, { date: "2026-12-14", bookings: 110, value: 660000, margin: 29000 }],
    suppliers: [score("air", "AirHub (mock)", { share: 60, value: 720000 }), score("sky", "Skyline Travel (mock)", { uptimePct: 99.4, marginPct: 5.2, priceChangePct: 5.5, healthNow: "OPEN" })],
    sectors: [{ origin: "DEL", destination: "BOM", bookings: 40, value: 220000, avgFare: 5500, topSupplier: "AirHub (mock)" }],
    destinations: [{ city: "Goa", bookings: 12, roomNights: 36, value: 280000, avgNightlyRate: 7800, topSupplier: "StayGrid (demo)" }],
    failures: [{ reason: "Payment declined", count: 6 }],
  });

  it("shows totals, call-outs, the scorecard and top lists, and refetches for a new period", async () => {
    const seen = mockFetch({
      "GET /api/reports/suppliers?days=30&product=ALL": () => ({ body: report(30) }),
      "GET /api/reports/suppliers?days=7&product=ALL": () => ({ body: report(7) }),
    });
    render(<ReportsPage me={me(["reports"])} onSignedOut={noop} />);
    expect(await screen.findByText("₹1.25 Cr")).toBeTruthy();
    expect(screen.getByText(/▼ 3.5% vs previous/)).toBeTruthy();
    expect(screen.getByRole("note").textContent).toMatch(/^Demo data/);
    expect(screen.getByText(/Skyline Travel \(mock\) is below the 99.9% uptime target/)).toBeTruthy();
    expect(screen.getByText("Breach")).toBeTruthy();
    expect(screen.getByText("Paused")).toBeTruthy();
    expect(screen.getByText("DEL → BOM")).toBeTruthy();
    expect(screen.getByText("Goa")).toBeTruthy();
    fireEvent.mouseEnter(screen.getAllByTestId("bar-hit")[1]!);
    expect(screen.getByRole("status").textContent).toContain("110 bookings");
    fireEvent.click(screen.getByRole("button", { name: "Show as table" }));
    expect(screen.getByRole("table", { name: /Daily bookings/ })).toBeTruthy();
    fireEvent.click(screen.getByRole("radio", { name: "7 days" }));
    await waitFor(() => expect(seen.some((s) => s.url.includes("days=7"))).toBe(true));
  });

  it("uses the all-banks report for the platform team", async () => {
    const seen = mockFetch({ "GET /api/platform/reports/suppliers?days=30&product=ALL": () => ({ body: report(30) }) });
    render(<ReportsPage me={{ ...me([]), platform: true, tenant: "" }} onSignedOut={noop} scope="platform" />);
    expect(await screen.findByText(/for all banks/)).toBeTruthy();
    expect(seen[0]!.url).toContain("/api/platform/");
  });

  it("is closed without the reports right, and call-outs skip what is fine", () => {
    render(<ReportsPage me={me(["branding"])} onSignedOut={noop} />);
    expect(screen.getByRole("note").textContent).toContain("Reports right");
    const calm = { ...report(7), suppliers: [score("air", "AirHub (mock)")] };
    expect(insightsFor(calm)).toHaveLength(2);
  });
});

describe("theme and branding", () => {
  it("blocks a primary colour too light for white text", async () => {
    mockFetch({ "GET /api/experience": () => ({ body: experience() }) });
    render(<BrandingPage me={me()} onSignedOut={noop} />);
    const hex = await screen.findByLabelText("Primary colour hex");
    fireEvent.change(hex, { target: { value: "#FFE066" } });
    expect(screen.getByRole("alert").textContent).toMatch(/hard to read/);
    expect((screen.getByRole("button", { name: "Publish to app" }) as HTMLButtonElement).disabled).toBe(true);
  });

  it("publishes theme, colours, fonts and points name, then the theme's starting layout if asked", async () => {
    const seen = mockFetch({
      "GET /api/experience": () => ({ body: experience() }),
      "PUT /api/branding": (b) => ({ body: b }),
      "PUT /api/theme": () => ({ body: experience() }),
    });
    render(<BrandingPage me={me()} onSignedOut={noop} />);
    fireEvent.click(await screen.findByRole("button", { name: /^Vivid/ }));
    fireEvent.click(screen.getByRole("button", { name: "Forest green" }));
    fireEvent.click(within(screen.getByRole("group", { name: "Body font" })).getByRole("button", { name: "Poppins" }));
    fireEvent.change(screen.getByLabelText("Points programme name"), { target: { value: "Aurora Stars" } });
    fireEvent.click(screen.getByLabelText(/starting home layout/));
    fireEvent.click(screen.getByRole("button", { name: "Publish to app" }));
    await screen.findByText(/^Published/);
    const put = seen.find((s) => s.method === "PUT" && s.url === "/api/branding")!;
    expect(put.headers["x-tp-console"]).toBe("1");
    expect(put.body).toEqual({
      theme: "VIVID", primaryColor: "#0F6B53", accentColor: "#D4B57A", logoUrl: "/assets/demo/aurora/logo.svg",
      headingFont: null, bodyFont: "Poppins", pointsName: "Aurora Stars", pointsDisplay: { mode: "OFF_FARE", earnPercent: "2" },
    });
    expect(seen.find((s) => s.url === "/api/theme")?.body).toEqual({ theme: "VIVID", applyPresetLayout: true });
  });

  it("switches fares to show points earned, with a checked earn rate", async () => {
    const seen = mockFetch({
      "GET /api/experience": () => ({ body: experience() }),
      "PUT /api/branding": (b) => ({ body: b }),
    });
    render(<BrandingPage me={me()} onSignedOut={noop} />);
    fireEvent.click(await screen.findByLabelText(/^Points earned/));
    const rate = screen.getByLabelText("Earn rate percent");
    fireEvent.change(rate, { target: { value: "25" } });
    expect(screen.getByRole("alert").textContent).toMatch(/up to 20%/);
    expect((screen.getByRole("button", { name: "Publish to app" }) as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(rate, { target: { value: "3" } });
    expect(screen.getByText(/customer earns ₹180 in Aurora Points/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Publish to app" }));
    await screen.findByText(/^Published/);
    const put = seen.find((s) => s.method === "PUT" && s.url === "/api/branding")!;
    expect((put.body as { pointsDisplay: unknown }).pointsDisplay).toEqual({ mode: "EARN", earnPercent: "3" });
  });

  it("is read-only without the branding role", async () => {
    mockFetch({ "GET /api/experience": () => ({ body: experience() }) });
    render(<BrandingPage me={me(["rules"])} onSignedOut={noop} />);
    expect(await screen.findByRole("note")).toBeTruthy();
    expect((screen.getByRole("button", { name: /^Vivid/ }) as HTMLButtonElement).disabled).toBe(true);
  });
});

describe("home layout", () => {
  it("hides, reorders and publishes widgets; search cannot be hidden", async () => {
    const seen = mockFetch({
      "GET /api/experience": () => ({ body: experience() }),
      "GET /api/layouts": () => ({ body: layouts() }),
      "POST /api/layouts": (b) => ({ status: 201, body: { ...experience().layout, version: 3, widgets: (b as { widgets: string[] }).widgets } }),
    });
    render(<LayoutPage me={me()} onSignedOut={noop} />);
    expect(((await screen.findByRole("button", { name: "Show Search box" })) as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(screen.getByRole("button", { name: "Show Trust strip" }));
    fireEvent.click(screen.getByRole("button", { name: "Move Points balance up" }));
    fireEvent.click(screen.getByRole("button", { name: "Publish to app" }));
    await screen.findByText(/^Published/);
    expect(seen.find((s) => s.method === "POST")?.body).toEqual({ widgets: ["GREET", "BALANCE", "SEARCH", "OFFER"], activate: true, note: "Published from console" });
  });

  it("rolls back to an earlier version", async () => {
    const seen = mockFetch({
      "GET /api/experience": () => ({ body: experience() }),
      "GET /api/layouts": () => ({ body: layouts() }),
      "POST /api/layouts/1/activate": () => ({ body: layouts()[0] }),
    });
    render(<LayoutPage me={me()} onSignedOut={noop} />);
    fireEvent.click(await screen.findByRole("button", { name: "Make live" }));
    await screen.findByText("Version 1 is live again.");
    expect(seen.some((s) => s.method === "POST" && s.url === "/api/layouts/1/activate")).toBe(true);
  });
});

describe("search rules", () => {
  it("adds a markup rule, simulates the draft and publishes it", async () => {
    const seen = mockFetch({
      "GET /api/srp/policy": () => ({ body: policy() }),
      "POST /api/srp/simulate": () => ({ body: simulation() }),
      "PUT /api/srp/policy": (b) => ({ body: b }),
    });
    render(<RulesPage me={me()} onSignedOut={noop} />);
    fireEvent.click(await screen.findByRole("button", { name: /^Best margin/ }));
    const form = screen.getByRole("form", { name: "Add markup rule" });
    fireEvent.change(within(form).getByLabelText("Rule name"), { target: { value: "Goa weekends" } });
    fireEvent.change(within(form).getByLabelText("To"), { target: { value: "goi" } });
    fireEvent.change(within(form).getByLabelText("Markup %"), { target: { value: "4" } });
    fireEvent.click(within(form).getByRole("button", { name: "Add rule" }));
    expect(screen.getByText("any to GOI")).toBeTruthy();

    fireEvent.click(screen.getByRole("button", { name: "Run simulation" }));
    const result = await screen.findByLabelText("Simulation result");
    expect(within(result).getByText("+₹450")).toBeTruthy();
    expect(within(result).getByText("Yes")).toBeTruthy();
    const sim = seen.find((s) => s.url === "/api/srp/simulate")!.body as { policy: { strategy: string }; search: { origin: string } };
    expect(sim.policy.strategy).toBe("MARGIN_FIRST");
    expect(sim.search.origin).toBe("DEL");

    fireEvent.click(screen.getByRole("button", { name: "Publish rules" }));
    await screen.findByText(/^Rules published/);
    const put = seen.find((s) => s.method === "PUT")!.body as { strategy: string; markupRules: Array<{ name: string; percent: number; match: { destination: string } }> };
    expect(put.strategy).toBe("MARGIN_FIRST");
    expect(put.markupRules[1]).toMatchObject({ name: "Goa weekends", percent: 4, match: { destination: "GOI" } });
  });

  it("shows rules read-only and hides margins without the rules role", async () => {
    mockFetch({ "GET /api/srp/policy": () => ({ body: policy() }) });
    render(<RulesPage me={me(["branding"])} onSignedOut={noop} />);
    expect(await screen.findByText("Metro routes")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Run simulation" })).toBeNull();
    expect(screen.queryByRole("form", { name: "Add markup rule" })).toBeNull();
    expect((screen.getByRole("button", { name: "Publish rules" }) as HTMLButtonElement).disabled).toBe(true);
  });

  it("shows the service's message when it refuses the rules", async () => {
    mockFetch({
      "GET /api/srp/policy": () => ({ body: policy() }),
      "PUT /api/srp/policy": () => ({ status: 400, body: { detail: "Markup 'Goa' cannot be negative" } }),
    });
    render(<RulesPage me={me()} onSignedOut={noop} />);
    fireEvent.click(await screen.findByRole("button", { name: /^Lowest fare first/ }));
    fireEvent.click(screen.getByRole("button", { name: "Publish rules" }));
    expect((await screen.findByRole("alert")).textContent).toMatch(/cannot be negative/);
  });
});

describe("suppliers", () => {
  it("switches a supplier off for this bank", async () => {
    const seen = mockFetch({
      "GET /api/suppliers": () => ({ body: suppliers() }),
      "PUT /api/suppliers/mock-a": (b) => ({ body: { ...suppliers()[0], ...(b as object) } }),
    });
    render(<SuppliersPage me={me()} onSignedOut={noop} />);
    expect(await screen.findByText("Paused after errors")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Mock flights A for this bank" }));
    await screen.findByText(/existing bookings stay serviceable/);
    expect(seen.find((s) => s.method === "PUT")?.body).toEqual({ enabled: false });
    expect(screen.getByRole("alert").textContent).toMatch(/no flights/);
  });

  it("cannot switch suppliers without the suppliers role", async () => {
    mockFetch({ "GET /api/suppliers": () => ({ body: suppliers() }) });
    render(<SuppliersPage me={me(["branding"])} onSignedOut={noop} />);
    const btn = await screen.findByRole("button", { name: "Mock flights A for this bank" });
    expect((btn as HTMLButtonElement).disabled).toBe(true);
  });
});

describe("brand helpers and preview", () => {
  it("computes contrast like the platform does", () => {
    expect(contrastWithWhite("#1E3A8A")).toBeGreaterThan(4.5);
    expect(contrastWithWhite("#FFE066")).toBeLessThan(4.5);
    expect(contrastWithWhite("nope")).toBe(0);
  });

  it("applies theme default fonts unless the bank chose its own", () => {
    const e = experience();
    const p = previewExperience(e, { ...e.branding, theme: "VIVID", headingFont: null, bodyFont: "Mukta" }, ["SEARCH"]);
    expect(p.branding.effectiveFonts).toEqual({ heading: "Bricolage Grotesque", body: "Mukta" });
    expect(p.layout.widgets).toEqual(["SEARCH"]);
  });

  it("posts the draft to the customer app only after it says it is ready, and only to its origin", async () => {
    render(<Preview experience={experience()} appUrl="http://localhost:5173" />);
    const frame = screen.getByTitle("Customer app preview") as HTMLIFrameElement;
    expect(frame.src).toBe("http://localhost:5173/?preview=1");
    const post = vi.fn();
    Object.defineProperty(frame, "contentWindow", { value: { postMessage: post } });
    act(() => { window.dispatchEvent(new MessageEvent("message", { data: { type: "tp:preview-ready" }, origin: "https://evil.example" })); });
    expect(post).not.toHaveBeenCalled();
    act(() => { window.dispatchEvent(new MessageEvent("message", { data: { type: "tp:preview-ready" }, origin: "http://localhost:5173" })); });
    await waitFor(() => expect(post).toHaveBeenCalledWith({ type: "tp:preview", experience: experience() }, "http://localhost:5173"));
  });
});
