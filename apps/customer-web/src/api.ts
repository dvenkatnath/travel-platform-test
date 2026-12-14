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
    /** How fares present points; the rupee value of a point comes from the bank's loyalty system (/api/points). */
    pointsDisplay?: PointsDisplay;
  };
  layout: { version: number; widgets: WidgetType[] };
}

export interface PointsDisplay {
  mode: "OFF_FARE" | "EARN";
  /** Share of the money paid given back as points, e.g. "3" for 3%. */
  earnPercent: string;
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

export type Gender = "MALE" | "FEMALE";

export interface Traveller {
  type: PaxType;
  title: string;
  firstName: string;
  lastName: string;
  dateOfBirth?: string;
  /** Only asked when the title does not say (Dr, Capt). */
  gender?: Gender | undefined;
  /** Two-letter country code. Airlines need it on Indian routes; defaults to India. */
  nationality?: string;
}

export interface Contact { email: string; phone: string }

export interface PaymentChoice { type: "CARD" | "UPI"; token: string }

export type BookingStep = "RECEIVED" | "PRICE_CHECKED" | "POINTS_HELD" | "PAYMENT_AUTHORIZED" | "TICKET_PENDING" | "TICKETED" | "DONE" | "UNDONE";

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
  /** The outbound flight's own price; {@link price} is the whole trip. */
  outboundPrice?: Money;
  /** The return flight of a round trip, or null for one way. */
  returnLeg?: ReturnLeg | null;
}

export interface ReturnLeg {
  pnr: string | null;
  segments: Segment[] | null;
  search: Search;
  fareFamily: string | null;
  fareType: string | null;
  promotion: string | null;
  price: Money;
}

export interface NewBooking {
  offerRef: string;
  search: Search;
  expectedPrice: number;
  pointsToUse: number;
  payment: PaymentChoice;
  travellers: Traveller[];
  contact: Contact;
  /** Round trips only: the chosen return fare, its search and the price the customer saw. */
  returnOfferRef?: string;
  returnSearch?: Search;
  returnExpectedPrice?: number;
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
  /** Set for a round trip: the day the customer flies back. Not sent to the flight search. */
  returnDate?: string;
}

export const isRoundTrip = (s: Search) => Boolean(s.returnDate);

/** The outbound flight's search, as the platform takes it. */
export function outboundSearch(s: Search): Search {
  const { returnDate: _ignored, ...leg } = s;
  return leg;
}

/** The return flight's search: the same route reversed, on the return date. */
export function returnSearch(s: Search): Search {
  return { ...outboundSearch(s), origin: s.destination, destination: s.origin, departureDate: s.returnDate ?? s.departureDate };
}

export interface Hotel {
  id: string;
  name: string;
  area: string;
  stars: number;
  rating: string;
  perNight: Money;
  total: Money;
  nights: number;
  perks: string[];
}

export interface HotelSearch { city: string; checkIn: string; checkOut: string; guests: number }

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
      body: JSON.stringify({ ...outboundSearch(search), sort }),
    }),
  points: () => call<Points>("/api/points"),
  quote: (offerRef: string, search: Search) =>
    call<Quote>("/api/flights/quote", { method: "POST", headers: JSON_HEADERS, body: JSON.stringify({ offerRef, search: outboundSearch(search) }) }),
  book: (booking: NewBooking) =>
    call<Booking>("/api/bookings", { method: "POST", headers: JSON_HEADERS, body: JSON.stringify(booking) }),
  booking: (id: string) => call<Booking>(`/api/bookings/${encodeURIComponent(id)}`),
  trips: () => call<Booking[]>("/api/trips"),
  hotels: (q: HotelSearch) =>
    call<{ hotels: Hotel[]; note: string }>("/api/hotels/search", { method: "POST", headers: JSON_HEADERS, body: JSON.stringify(q) }),
  personas: () => call<Record<string, Array<{ id: string; label: string }>>>("/sso/mock/personas"),
};
