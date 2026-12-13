import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Booking, Points, Quote, Search } from "../api";
import { FareGone } from "../api";
import { cardAmount, pointsRange, pointsValue } from "../points";
import { Done } from "../screens/Done";
import { Pay } from "../screens/Pay";
import { Processing } from "../screens/Processing";
import { blankTravellers, Review, travellerErrors } from "../screens/Review";
import { customer, experience } from "./fixtures";

afterEach(cleanup);

const search: Search = { origin: "DEL", destination: "BOM", departureDate: "2026-12-27", adults: 2, children: 1, infants: 0 };
const points: Points = { available: 42500, value: "21250", programme: { pointsName: "Aurora Points", rupeesPerPoint: "0.50", minRedeem: 500 } };
const quote: Quote = {
  offerRef: "ref", fareFamily: "Saver", fareType: "PUBLISHED", refundable: false, checkedBaggageKg: 15, seatsLeft: 4,
  expiresAt: "2026-12-27T00:00:00Z", price: { amount: "6000", currency: "INR" }, strikePrice: { amount: "6300", currency: "INR" },
  promotion: "₹300 off with Aurora card",
  segments: [{ carrierCode: "K7", flightNumber: "101", origin: "DEL", destination: "BOM", departure: "2026-12-27T06:00+05:30", arrival: "2026-12-27T08:10+05:30" }],
};
const booking = (patch: Partial<Booking>): Booking => ({
  id: "BKABCD2345", status: "PENDING", step: "RECEIVED", pnr: null, segments: quote.segments, search, fareFamily: "Saver",
  fareType: "PUBLISHED", promotion: null, price: { amount: "6000.00", currency: "INR" }, pointsUsed: 4000,
  pointsValue: { amount: "2000.00", currency: "INR" }, cardAmount: { amount: "4000.00", currency: "INR" }, paymentLabel: "Visa ending 4242",
  travellers: [{ type: "ADULT", name: "Ms Asha Rao" }], failure: null, createdAt: "2026-12-13T10:00:00Z", ...patch,
});

describe("points maths", () => {
  it("never lets points pay more than the fare and rounds value down", () => {
    expect(pointsValue(1001, 0.5)).toBe(500);
    expect(pointsRange(points, 6000)).toEqual({ min: 500, max: 12000, usable: true });
    expect(pointsRange({ ...points, available: 300 }, 6000).usable).toBe(false);
    expect(cardAmount(6000, 12000, 0.5)).toBe(0);
    expect(cardAmount(6000, 4000, 0.5)).toBe(4000);
  });
});

describe("Review", () => {
  it("prefills the first traveller and contact from the bank, and adds the rest blank", () => {
    const list = blankTravellers(search, customer);
    expect(list.map((t) => t.type)).toEqual(["ADULT", "ADULT", "CHILD"]);
    expect(list[0]).toMatchObject({ title: "Ms", firstName: "Asha", lastName: "Rao" });
    expect(travellerErrors(list[2]!)).toContain("Date of birth");
    expect(travellerErrors({ type: "ADULT", title: "", firstName: "R2", lastName: "Rao" })).toContain("First name as on ID");
  });

  it("shows the checked price and only continues once every traveller is complete", async () => {
    const onContinue = vi.fn();
    render(<Review experience={experience()} customer={customer} search={{ ...search, adults: 1, children: 0 }} offerRef="ref"
      onBack={() => {}} onSessionExpired={() => {}} onContinue={onContinue} loadQuote={vi.fn().mockResolvedValue(quote)} />);
    expect(await screen.findByText("₹6,000")).toBeTruthy();
    expect((screen.getByLabelText("Email") as HTMLInputElement).value).toBe("asha.rao@example.com");
    fireEvent.change(screen.getByLabelText("Last name"), { target: { value: "" } });
    fireEvent.click(screen.getByText("Continue to pay"));
    expect(onContinue).not.toHaveBeenCalled();
    expect(screen.getByRole("alert").textContent).toContain("Last name");
    fireEvent.change(screen.getByLabelText("Last name"), { target: { value: "Rao" } });
    fireEvent.click(screen.getByText("Continue to pay"));
    expect(onContinue).toHaveBeenCalledWith(quote, [expect.objectContaining({ lastName: "Rao" })], expect.anything());
  });

  it("explains when the fare has gone", async () => {
    render(<Review experience={experience()} customer={customer} search={search} offerRef="ref" onBack={() => {}}
      onSessionExpired={() => {}} onContinue={() => {}} loadQuote={vi.fn().mockRejectedValue(new FareGone("This fare is no longer available."))} />);
    expect((await screen.findByRole("alert")).textContent).toContain("no longer available");
  });
});

describe("Pay", () => {
  const props = {
    experience: experience(), customer, search: { ...search, adults: 1, children: 0 }, quote,
    travellers: [{ type: "ADULT" as const, title: "Ms", firstName: "Asha", lastName: "Rao" }],
    contact: { email: "a@b.in", phone: "+91 98200 00000" }, onBack: () => {}, onSessionExpired: () => {},
  };

  it("mixes points and card, and books with exactly what the customer saw", async () => {
    const book = vi.fn().mockResolvedValue(booking({}));
    const onStarted = vi.fn();
    render(<Pay {...props} onStarted={onStarted} book={book} loadPoints={vi.fn().mockResolvedValue(points)} />);
    const slider = await screen.findByLabelText("Aurora Points to use");
    fireEvent.change(slider, { target: { value: "4000" } });
    expect(screen.getByRole("button", { name: "Pay ₹4,000" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Pay ₹4,000" }));
    await waitFor(() => expect(onStarted).toHaveBeenCalled());
    expect(book).toHaveBeenCalledWith(expect.objectContaining({
      offerRef: "ref", expectedPrice: 6000, pointsToUse: 4000, payment: { type: "CARD", token: "tok_visa_4242" },
    }));
  });

  it("books entirely with points when they cover the fare", async () => {
    render(<Pay {...props} onStarted={() => {}} book={vi.fn()} loadPoints={vi.fn().mockResolvedValue(points)} />);
    await screen.findByLabelText("Aurora Points to use");
    fireEvent.click(screen.getByText("Max"));
    expect(screen.getByRole("button", { name: "Book with Aurora Points" })).toBeTruthy();
    expect(screen.queryByRole("region", { name: "Pay the rest" })).toBeNull();
  });

  it("lets the customer pay in full when points are down", async () => {
    render(<Pay {...props} onStarted={() => {}} book={vi.fn()} loadPoints={vi.fn().mockRejectedValue(new Error("down"))} />);
    expect(await screen.findByText(/unavailable right now/)).toBeTruthy();
    expect(screen.getByRole("button", { name: "Pay ₹6,000" })).toBeTruthy();
  });
});

describe("Processing and result", () => {
  it("follows the booking until it settles", async () => {
    const onUpdate = vi.fn();
    const load = vi.fn().mockResolvedValue(booking({ status: "CONFIRMED", step: "DONE", pnr: "K7Q2ZP" }));
    render(<Processing experience={experience()} booking={booking({ step: "POINTS_HELD" })} onUpdate={onUpdate}
      onSessionExpired={() => {}} load={load} intervalMs={1} />);
    expect(screen.getByText("Authorising payment").closest("li")!.getAttribute("aria-current")).toBe("step");
    await waitFor(() => expect(onUpdate).toHaveBeenCalledWith(expect.objectContaining({ status: "CONFIRMED" })));
  });

  it("shows the PNR and what was paid with points and card", () => {
    render(<Done experience={experience()} booking={booking({ status: "CONFIRMED", step: "DONE", pnr: "K7Q2ZP" })} onHome={() => {}} onRetry={() => {}} />);
    expect(screen.getByText("K7Q2ZP")).toBeTruthy();
    expect(screen.getByText("4,000 Aurora Points")).toBeTruthy();
    expect(screen.getByText("Paid by Visa ending 4242")).toBeTruthy();
  });

  it("says plainly that nothing was charged when a booking fails", () => {
    render(<Done experience={experience()} onHome={() => {}} onRetry={() => {}}
      booking={booking({ status: "FAILED", step: "UNDONE", failure: { code: "PAYMENT_DECLINED", message: "Your payment was declined. Nothing was charged." } })} />);
    expect(screen.getByRole("alert").textContent).toContain("Nothing was charged");
    expect(screen.getByRole("alert").textContent).toContain("Aurora Points were returned");
  });
});
