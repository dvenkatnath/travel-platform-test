/** Types and calls for the customer BFF. Shapes mirror the platform APIs (see the service READMEs). */

export type ThemeName = "CLASSIC" | "PREMIUM" | "VIVID";
export type WidgetType = "GREET" | "TABS" | "SEARCH" | "BALANCE" | "OFFER" | "TRIPS" | "TRUST";

export interface Experience {
  tenant: { id: string; displayName: string; status: string };
  branding: {
    theme: ThemeName;
    primaryColor: string;
    accentColor: string;
    logoUrl: string | null;
    effectiveFonts: { heading: string; body: string };
    pointsName: string;
  };
  layout: { version: number; widgets: WidgetType[] };
}

export interface Customer {
  tenant: string;
  firstName: string;
  segment: string;
  pointsBalance: number;
  eligibleFareTypes: string[];
  /** What the bank shared to prefill checkout. */
  profile: { title?: string; lastName?: string; email?: string; phone?: string };
}

export interface Points {
  available: number;
  value: string;
  programme: { pointsName: string; rupeesPerPoint: string; minRedeem: number };
}

export interface Quote {
  offerRef: string;
  segments: Segment[];
  fareFamily: string;
  fareType: string;
  refundable: boolean;
  checkedBaggageKg: number;
  seatsLeft: number;
  expiresAt: string;
  price: Money;
  strikePrice: Money | null;
  promotion: string | null;
}

export type PaxType = "ADULT" | "CHILD" | "INFANT";

export interface Traveller {
  type: PaxType;
  title: string;
  firstName: string;
  lastName: string;
  dateOfBirth?: string;
}

export interface Contact { email: string; phone: string }

export interface PaymentChoice { type: "CARD" | "UPI"; token: string }

export type BookingStep = "RECEIVED" | "PRICE_CHECKED" | "POINTS_HELD" | "PAYMENT_AUTHORIZED" | "TICKETED" | "DONE" | "UNDONE";

export interface Booking {
  id: string;
  status: "PENDING" | "CONFIRMED" | "FAILED";
  step: BookingStep;
  pnr: string | null;
  segments: Segment[] | null;
  search: Search;
  fareFamily: string | null;
  fareType: string | null;
  promotion: string | null;
  price: Money;
  pointsUsed: number;
  pointsValue: Money;
  cardAmount: Money | null;
  paymentLabel: string | null;
  travellers: Array<{ type: PaxType; name: string }>;
  failure: { code: string; message: string } | null;
  createdAt: string;
}

export interface NewBooking {
  offerRef: string;
  search: Search;
  expectedPrice: number;
  pointsToUse: number;
  payment: PaymentChoice;
  travellers: Traveller[];
  contact: Contact;
}

export interface Money { amount: string; currency: string }

export interface Segment {
  carrierCode: string;
  flightNumber: string;
  origin: string;
  destination: string;
  departure: string;
  arrival: string;
}

export type Badge = "RECOMMENDED" | "CHEAPEST" | "FASTEST" | "PROMO";

export interface Fare {
  offerRef: string;
  fareFamily: string;
  fareType: string;
  price: Money;
  strikePrice: Money | null;
  promotion: string | null;
  refundable: boolean;
  checkedBaggageKg: number;
  seatsLeft: number;
}

export interface Journey {
  journeyKey: string;
  segments: Segment[];
  stops: number;
  durationMinutes: number;
  badges: Badge[];
  fromPrice: Money;
  fares: Fare[];
}

export type SortOrder = "RECOMMENDED" | "CHEAPEST" | "FASTEST" | "EARLIEST";

export interface Results {
  count: number;
  summary: { cheapestPrice: Money; fastestMinutes: number; fastestPrice: Money; recommendedPrice: Money } | null;
  topPick: { journeyKey: string; reasons: string[] } | null;
  journeys: Journey[];
}

export interface Search {
  origin: string;
  destination: string;
  departureDate: string;
  adults: number;
  children: number;
  infants: number;
}

export class SessionExpired extends Error {}

/** The fare is gone (sold out or expired) between results and checkout. */
export class FareGone extends Error {}

const JSON_HEADERS = { "Content-Type": "application/json" };

async function call<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, { credentials: "same-origin", ...init });
  if (res.status === 401) throw new SessionExpired();
  if (res.status === 410) throw new FareGone("This fare is no longer available. Please pick another flight.");
  if (!res.ok) {
    const body = (await res.json().catch(() => ({}))) as { detail?: string };
    throw new Error(body.detail ?? "Something went wrong. Please try again.");
  }
  return (await res.json()) as T;
}

export const api = {
  session: () => call<Customer>("/api/session"),
  experience: () => call<Experience>("/api/experience"),
  results: (search: Search, sort: SortOrder) =>
    call<Results>("/api/flights/results", {
      method: "POST",
      headers: JSON_HEADERS,
      body: JSON.stringify({ ...search, sort }),
    }),
  points: () => call<Points>("/api/points"),
  quote: (offerRef: string, search: Search) =>
    call<Quote>("/api/flights/quote", { method: "POST", headers: JSON_HEADERS, body: JSON.stringify({ offerRef, search }) }),
  book: (booking: NewBooking) =>
    call<Booking>("/api/bookings", { method: "POST", headers: JSON_HEADERS, body: JSON.stringify(booking) }),
  booking: (id: string) => call<Booking>(`/api/bookings/${encodeURIComponent(id)}`),
  trips: () => call<Booking[]>("/api/trips"),
  personas: () => call<Record<string, Array<{ id: string; label: string }>>>("/sso/mock/personas"),
};
