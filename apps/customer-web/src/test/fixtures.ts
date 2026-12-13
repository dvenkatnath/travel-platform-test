import type { Customer, Experience, Journey, Results } from "../api";

export const experience = (theme: Experience["branding"]["theme"] = "PREMIUM", widgets: string[] = ["GREET", "SEARCH", "BALANCE", "TRUST", "OFFER"]): Experience => ({
  tenant: { id: "aurora", displayName: "Aurora Bank", status: "ACTIVE" },
  branding: {
    theme, primaryColor: "#1E3A8A", accentColor: "#D4B57A", logoUrl: null,
    effectiveFonts: { heading: "Instrument Serif", body: "DM Sans" }, pointsName: "Aurora Points",
  },
  layout: { version: 2, widgets: widgets as Experience["layout"]["widgets"] },
});

export const customer: Customer = {
  tenant: "aurora", firstName: "Asha", segment: "INFINITE", pointsBalance: 42500, eligibleFareTypes: [],
  profile: { title: "Ms", lastName: "Rao", email: "asha.rao@example.com", phone: "+91 98200 10001" },
};

const money = (amount: string) => ({ amount, currency: "INR" });

export const journey = (key: string, from: string, dep = "2026-12-27T06:00+05:30", arr = "2026-12-27T08:10+05:30"): Journey => ({
  journeyKey: key,
  segments: [{ carrierCode: "K7", flightNumber: key, origin: "DEL", destination: "BOM", departure: dep, arrival: arr }],
  stops: 0, durationMinutes: 130, badges: [], fromPrice: money(from),
  fares: [
    { offerRef: `${key}-s`, fareFamily: "Saver", fareType: "PUBLISHED", price: money(from), strikePrice: money(String(Number(from) + 300)),
      promotion: "₹300 off with Aurora card", refundable: false, checkedBaggageKg: 15, seatsLeft: 3 },
    { offerRef: `${key}-f`, fareFamily: "Flexi", fareType: "PUBLISHED", price: money(String(Number(from) + 1200)), strikePrice: null,
      promotion: null, refundable: true, checkedBaggageKg: 25, seatsLeft: 9 },
  ],
});

export const results = (): Results => ({
  count: 3,
  summary: { cheapestPrice: money("5378"), fastestMinutes: 125, fastestPrice: money("6100"), recommendedPrice: money("5600") },
  topPick: { journeyKey: "102", reasons: ["Non-stop", "Within ₹222 of the cheapest"] },
  journeys: [journey("101", "5378"), journey("102", "5600", "2026-12-27T09:00+05:30", "2026-12-27T11:10+05:30"), journey("103", "6100")],
});
