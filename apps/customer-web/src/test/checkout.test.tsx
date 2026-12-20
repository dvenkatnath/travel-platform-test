import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Booking, Points, Quote, Search } from "../api";
import { FareGone } from "../api";
import { cardAmount, earnPoints, pointsLine, pointsRange, pointsValue } from "../points";
import { Done, hotelSearchFor } from "../screens/Done";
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
    // Max covers the whole fare even when a point's value rounds down (no ₹1 left to pay).
    const miles = { available: 50000, value: "20000", programme: { pointsName: "Miles", rupeesPerPoint: "0.40", minRedeem: 500 } };
    const max = pointsRange(miles, 5135).max;
    expect(max).toBe(12838);
    expect(cardAmount(5135, max, 0.4)).toBe(0);
    // Never more points than the fare is worth.
    expect(pointsValue(pointsRange({ ...miles, programme: { ...miles.programme, rupeesPerPoint: "2" } }, 5135).max, 2)).toBeLessThanOrEqual(5135);
    expect(cardAmount(6000, 12000, 0.5)).toBe(0);
    expect(cardAmount(6000, 4000, 0.5)).toBe(4000);
  });
});

describe("points shown on fares", () => {
  it("shows money off from the live balance, or points earned at the bank's value per point", () => {
    // Aurora: 42,500 points at ₹0.50 = ₹21,250, so a ₹6,000 fare can be fully covered.
    expect(pointsLine({ mode: "OFF_FARE", earnPercent: "2" }, points, 6000, "Aurora Points")).toBe("Up to ₹6,000 off with Aurora Points");
    expect(pointsLine(undefined, { ...points, available: 4000 }, 6000, "Aurora Points")).toBe("Up to ₹2,000 off with Aurora Points");
    expect(pointsLine(undefined, { ...points, available: 100 }, 6000, "Aurora Points")).toBeNull();
    // 3% of ₹6,000 = ₹180 back; at ₹0.40 a point (Meridian) that is 450 points; at ₹0.50, 360; at ₹1, 180.
    expect(earnPoints(6000, 3, 0.4)).toBe(450);
    expect(pointsLine({ mode: "EARN", earnPercent: "3" }, points, 6000, "Aurora Points")).toBe("Earn 360 Aurora Points");
    expect(earnPoints(6000, 3, 1)).toBe(180);
    expect(pointsLine({ mode: "EARN", earnPercent: "3" }, null, 6000, "Aurora Points")).toBeNull();
  });
});

describe("Review", () => {
  it("prefills the first traveller and contact from the bank, and adds the rest blank", () => {
    const list = blankTravellers(search, customer);
    expect(list.map((t) => t.type)).toEqual(["ADULT", "ADULT", "CHILD"]);
    expect(list[0]).toMatchObject({ title: "Ms", firstName: "Asha", lastName: "Rao" });
    expect(travellerErrors(list[2]!)).toContain("Date of birth");
    expect(travellerErrors({ type: "ADULT", title: "", firstName: "R2", lastName: "Rao" })).toContain("First name as on ID");
    expect(list.every((t) => t.nationality === "IN")).toBe(true);
  });

  it("asks for a title, a gender when the title doesn't say, and a nationality", () => {
    const asha = { type: "ADULT" as const, title: "Ms", firstName: "Asha", lastName: "Rao", nationality: "IN" };
    expect(travellerErrors(asha)).toEqual([]);
    expect(travellerErrors({ ...asha, title: "" })).toContain("Title");
    expect(travellerErrors({ ...asha, title: "Dr" })).toContain("Gender");
    expect(travellerErrors({ ...asha, title: "Dr", gender: "FEMALE" })).toEqual([]);
    expect(travellerErrors({ ...asha, nationality: "" })).toContain("Nationality");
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
    expect(onContinue).toHaveBeenCalledWith(quote, null, [expect.objectContaining({ lastName: "Rao" })], expect.anything());
  });

  it("checks both flights of a round trip and shows one total", async () => {
    const back: Quote = { ...quote, offerRef: "back", price: { amount: "4500", currency: "INR" },
      segments: [{ carrierCode: "M9", flightNumber: "202", origin: "BOM", destination: "DEL", departure: "2026-12-31T18:00+05:30", arrival: "2026-12-31T20:10+05:30" }] };
    const loadQuote = vi.fn((ref: string, _s: Search) => Promise.resolve(ref === "back" ? back : quote));
    const onContinue = vi.fn();
    render(<Review experience={experience()} customer={customer} search={{ ...search, adults: 1, children: 0, returnDate: "2026-12-31" }}
      offerRef="ref" returnOfferRef="back" onBack={() => {}} onSessionExpired={() => {}} onContinue={onContinue} loadQuote={loadQuote} />);
    expect(await screen.findByRole("region", { name: "Flight back" })).toBeTruthy();
    expect(loadQuote).toHaveBeenCalledWith("back", expect.objectContaining({ origin: "BOM", destination: "DEL", departureDate: "2026-12-31" }));
    expect(loadQuote.mock.calls[0]![1]).not.toHaveProperty("returnDate");
    expect(screen.getByText("₹10,500")).toBeTruthy();
    expect(screen.queryByRole("status")).toBeNull();
    fireEvent.click(screen.getByText("Continue to pay"));
    expect(onContinue).toHaveBeenCalledWith(quote, back, expect.anything(), expect.anything());
  });

  it("calls out a fare the airline re-priced, instead of changing it silently", async () => {
    render(<Review experience={experience()} customer={customer} search={search} offerRef="ref" seenPrice={5880}
      onBack={() => {}} onSessionExpired={() => {}} onContinue={() => {}} loadQuote={vi.fn().mockResolvedValue(quote)} />);
    expect((await screen.findByRole("status")).textContent).toContain("₹5,880 is now ₹6,000");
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

  it("pays for both flights of a round trip in one go", async () => {
    const back: Quote = { ...quote, offerRef: "back", price: { amount: "4500", currency: "INR" } };
    const book = vi.fn().mockResolvedValue(booking({}));
    render(<Pay {...props} search={{ ...props.search, returnDate: "2026-12-31" }} returnQuote={back} onStarted={() => {}} book={book}
      loadPoints={vi.fn().mockRejectedValue(new Error("down"))} />);
    fireEvent.click(await screen.findByRole("button", { name: "Pay ₹10,500" }));
    await waitFor(() => expect(book).toHaveBeenCalled());
    const sent = book.mock.calls[0]![0];
    expect(sent).toMatchObject({ offerRef: "ref", expectedPrice: 6000, returnOfferRef: "back", returnExpectedPrice: 4500,
      returnSearch: { origin: "BOM", destination: "DEL", departureDate: "2026-12-31" } });
    expect(sent.search).not.toHaveProperty("returnDate");
  });

  it("shows the points a bank that presents earning will credit", async () => {
    const meridian = { ...experience(), branding: { ...experience().branding, pointsName: "Meridian Miles", pointsDisplay: { mode: "EARN" as const, earnPercent: "3" } } };
    const miles: Points = { available: 18200, value: "7280", programme: { pointsName: "Meridian Miles", rupeesPerPoint: "0.40", minRedeem: 500 } };
    render(<Pay {...props} experience={meridian} onStarted={() => {}} book={vi.fn()} loadPoints={vi.fn().mockResolvedValue(miles)} />);
    // Earning banks start with no points used: the full ₹6,000 earns 3% = ₹180 = 450 miles.
    expect(await screen.findByText("450 Meridian Miles")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Pay ₹6,000" })).toBeTruthy();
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

  it("explains when the airline is slow to issue the ticket", () => {
    render(<Processing experience={experience()} booking={booking({ step: "TICKET_PENDING" })} onUpdate={() => {}}
      onSessionExpired={() => {}} load={vi.fn(() => new Promise<Booking>(() => {}))} intervalMs={60_000} />);
    expect(screen.getByText("Booking with the airline").closest("li")!.getAttribute("aria-current")).toBe("step");
    expect(screen.getByRole("status").textContent).toContain("taking longer than usual");
  });

  it("shows the PNR and what was paid with points and card", () => {
    render(<Done experience={experience()} booking={booking({ status: "CONFIRMED", step: "DONE", pnr: "K7Q2ZP" })} onHome={() => {}} onRetry={() => {}} />);
    expect(screen.getByText("K7Q2ZP")).toBeTruthy();
    expect(screen.getByText("4,000 Aurora Points")).toBeTruthy();
    expect(screen.getByText("Paid by Visa ending 4242")).toBeTruthy();
  });

  it("shows both PNRs of a round trip and nudges a hotel for the nights in between", () => {
    const onHotels = vi.fn();
    const back = { pnr: "M9X4KD", search: { ...search, origin: "BOM", destination: "DEL", departureDate: "2026-12-31" }, fareFamily: "Saver",
      fareType: "PUBLISHED", promotion: null, price: { amount: "4500.00", currency: "INR" },
      segments: [{ carrierCode: "M9", flightNumber: "202", origin: "BOM", destination: "DEL", departure: "2026-12-31T18:00+05:30", arrival: "2026-12-31T20:10+05:30" }] };
    const b = booking({ status: "CONFIRMED", step: "DONE", pnr: "K7Q2ZP", returnLeg: back, outboundPrice: { amount: "6000.00", currency: "INR" },
      price: { amount: "10500.00", currency: "INR" } });
    render(<Done experience={experience()} booking={b} onHome={() => {}} onRetry={() => {}} onHotels={onHotels} />);
    expect(screen.getByText("K7Q2ZP · M9X4KD")).toBeTruthy();
    expect(screen.getByText("Flight back")).toBeTruthy();
    expect(screen.getByText("Need a hotel in Mumbai?")).toBeTruthy();
    fireEvent.click(screen.getByText("Find hotels"));
    expect(onHotels).toHaveBeenCalledWith({ city: "BOM", checkIn: "2026-12-27", checkOut: "2026-12-31", guests: 3 });
  });

  it("suggests two nights from landing for a one-way trip", () => {
    const late = [{ ...quote.segments[0]!, departure: "2026-12-27T22:30+05:30", arrival: "2026-12-28T00:40+05:30" }];
    expect(hotelSearchFor(booking({ status: "CONFIRMED", segments: late }))).toEqual({ city: "BOM", checkIn: "2026-12-28", checkOut: "2026-12-30", guests: 3 });
  });

  it("says plainly that nothing was charged when a booking fails", () => {
    render(<Done experience={experience()} onHome={() => {}} onRetry={() => {}}
      booking={booking({ status: "FAILED", step: "UNDONE", failure: { code: "PAYMENT_DECLINED", message: "Your payment was declined. Nothing was charged." } })} />);
    expect(screen.getByRole("alert").textContent).toContain("Nothing was charged");
    expect(screen.getByRole("alert").textContent).toContain("Aurora Points were returned");
  });
});
