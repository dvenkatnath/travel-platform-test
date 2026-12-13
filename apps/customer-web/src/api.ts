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

async function call<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, { credentials: "same-origin", ...init });
  if (res.status === 401) throw new SessionExpired();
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
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ ...search, sort }),
    }),
  personas: () => call<Record<string, Array<{ id: string; label: string }>>>("/sso/mock/personas"),
};
