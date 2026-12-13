/**
 * TypeScript view of the canonical travel model (libs/java/travel-model), as the BFFs and
 * front ends receive it over JSON. Money travels as a decimal string so no precision is lost.
 * Keep field names in step with the Java records.
 */

export type CurrencyCode = "INR" | (string & {});

export interface Money {
  amount: string;
  currency: CurrencyCode;
}

export type CabinClass = "ECONOMY" | "PREMIUM_ECONOMY" | "BUSINESS" | "FIRST";

export type FareType =
  | "PUBLISHED"
  | "CORPORATE"
  | "SME"
  | "STUDENT"
  | "SENIOR_CITIZEN"
  | "ARMED_FORCES"
  | "DOCTORS_AND_NURSES";

export interface PassengerMix {
  adults: number;
  children: number;
  infants: number;
}

export interface FlightSearchRequest {
  origin: string;
  destination: string;
  departureDate: string; // ISO date, e.g. 2027-01-10
  returnDate?: string;
  passengers: PassengerMix;
  cabin: CabinClass;
}

export interface FlightSegment {
  carrierCode: string;
  flightNumber: string;
  origin: string;
  destination: string;
  departure: string; // ISO date-time with offset
  arrival: string;
}

export interface Itinerary {
  segments: FlightSegment[];
}

export interface FareBreakdown {
  baseFare: Money;
  taxes: Money;
  supplierFees: Money;
}

export interface FareOffer {
  supplierId: string;
  offerId: string;
  itinerary: Itinerary;
  cabin: CabinClass;
  fareType: FareType;
  fareFamily: string;
  price: FareBreakdown;
  refundable: boolean;
  checkedBaggageKg: number;
  seatsLeft: number; // -1 when unknown
  expiresAt: string;
}

/** Demo tenants. Real tenants come from the tenant registry; this list is for local tooling only. */
export const DEMO_TENANTS = ["aurora", "meridian", "saffron"] as const;
export type DemoTenant = (typeof DEMO_TENANTS)[number];

export function stops(itinerary: Itinerary): number {
  return Math.max(0, itinerary.segments.length - 1);
}
