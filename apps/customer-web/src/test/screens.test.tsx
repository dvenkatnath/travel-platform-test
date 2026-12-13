import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Search } from "../api";
import { FareSheet } from "../screens/FareSheet";
import { Home } from "../screens/Home";
import { Results } from "../screens/Results";
import { ThemeRoot } from "../theme/ThemeRoot";
import { customer, experience, journey, results } from "./fixtures";

afterEach(cleanup);

const search: Search = { origin: "DEL", destination: "BOM", departureDate: "2026-12-27", adults: 1, children: 0, infants: 0 };

const home = (widgets: string[], onSubmit = () => {}) => {
  const exp = experience("PREMIUM", widgets);
  return render(
    <ThemeRoot experience={exp}>
      <Home experience={exp} customer={customer} search={search} onSearchChange={() => {}} onSubmit={onSubmit} />
    </ThemeRoot>,
  );
};

describe("Home", () => {
  it("renders the bank's widgets in the order of its layout", () => {
    const { container } = home(["BALANCE", "SEARCH", "GREET"]);
    const labels = [...container.querySelectorAll("main > section")].map((s) => s.getAttribute("aria-label"));
    expect(labels).toEqual(["Points balance", "Search flights", "Greeting"]);
    expect(screen.getByText("42,500")).toBeTruthy();
    expect(screen.getByText("Your next journey, considered.")).toBeTruthy();
  });

  it("skips widgets this build does not know, so newer layouts never break the app", () => {
    const { container } = home(["SEARCH", "LOYALTY_QUIZ"]);
    expect(container.querySelectorAll("main > section")).toHaveLength(1);
  });

  it("applies the bank theme as CSS variables", () => {
    const { container } = home(["SEARCH"]);
    const root = container.firstElementChild as HTMLElement;
    expect(root.className).toContain("theme-premium");
    expect(root.style.getPropertyValue("--search-btn-bg")).toBe("#D4B57A");
  });

  it("will not search when both cities are the same", () => {
    const onSubmit = vi.fn();
    const exp = experience("CLASSIC", ["SEARCH"]);
    render(<Home experience={exp} customer={customer} search={{ ...search, destination: "DEL" }} onSearchChange={() => {}} onSubmit={onSubmit} />);
    expect(screen.getByRole("alert").textContent).toContain("different cities");
    fireEvent.click(screen.getByText("Search flights"));
    expect(onSubmit).not.toHaveBeenCalled();
  });
});

describe("Results", () => {
  const props = { experience: experience(), search, onSearchChange: () => {}, onBack: () => {}, onSessionExpired: () => {} };

  it("shows sort values and the explained top pick", async () => {
    const load = vi.fn().mockResolvedValue(results());
    render(<Results {...props} onPick={() => {}} load={load} />);
    const pick = await screen.findByRole("region", { name: "Top pick" });
    expect(within(pick).getByText("Within ₹222 of the cheapest")).toBeTruthy();
    expect(within(pick).getByText("₹5,600")).toBeTruthy();
    expect(screen.getByRole("tab", { name: /Cheapest/ }).textContent).toContain("₹5,378");
    expect(screen.getByRole("tab", { name: /Fastest/ }).textContent).toContain("2h 5m");
    expect(screen.getAllByText("₹300 off with Aurora card").length).toBeGreaterThan(0);
  });

  it("asks the platform again when the sort changes, and drops the top pick outside Recommended", async () => {
    const load = vi.fn().mockResolvedValue(results());
    render(<Results {...props} onPick={() => {}} load={load} />);
    await screen.findByRole("region", { name: "Top pick" });
    fireEvent.click(screen.getByRole("tab", { name: /Cheapest/ }));
    await waitFor(() => expect(load).toHaveBeenLastCalledWith(search, "CHEAPEST"));
    await waitFor(() => expect(screen.queryByRole("region", { name: "Top pick" })).toBeNull());
  });

  it("hands over to sign-in when the session has expired", async () => {
    const { SessionExpired } = await import("../api");
    const onSessionExpired = vi.fn();
    render(<Results {...props} onSessionExpired={onSessionExpired} onPick={() => {}} load={vi.fn().mockRejectedValue(new SessionExpired())} />);
    await waitFor(() => expect(onSessionExpired).toHaveBeenCalled());
  });

  it("shows a friendly error", async () => {
    render(<Results {...props} onPick={() => {}} load={vi.fn().mockRejectedValue(new Error("Flights are unavailable right now."))} />);
    expect((await screen.findByRole("alert")).textContent).toContain("Flights are unavailable");
  });
});

describe("FareSheet", () => {
  it("lists fares cheapest first with what each includes, and continues with the chosen one", () => {
    const onContinue = vi.fn();
    render(<FareSheet journey={journey("101", "5378")} onClose={() => {}} onContinue={onContinue} />);
    const radios = screen.getAllByRole("radio");
    expect(radios).toHaveLength(2);
    expect(screen.getByText("3 seats left at this price")).toBeTruthy();
    expect(screen.getByText("Refundable")).toBeTruthy();
    fireEvent.click(radios[1]!);
    fireEvent.click(screen.getByText("Continue"));
    expect(onContinue).toHaveBeenCalledWith(expect.objectContaining({ fareFamily: "Flexi" }));
  });
});
