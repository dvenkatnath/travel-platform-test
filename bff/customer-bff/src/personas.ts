import type { HandoffClaims } from "./handoff.ts";

/** Fictional demo customers the mock bank login offers, so a demo can show personalisation. */
export interface Persona {
  id: string;
  label: string;
  claims: Omit<HandoffClaims, "bank" | "exp">;
}

export const PERSONAS: Record<string, Persona[]> = {
  aurora: [
    { id: "asha", label: "Asha, Infinite cardholder", claims: { sub: "aur-1001", firstName: "Asha", segment: "INFINITE", eligibleFareTypes: [], pointsBalance: 42500, profile: { title: "Ms", lastName: "Rao", email: "asha.rao@example.com", phone: "+91 98200 10001" } } },
    { id: "kabir", label: "Kabir, student", claims: { sub: "aur-1002", firstName: "Kabir", segment: "STANDARD", eligibleFareTypes: ["STUDENT"], pointsBalance: 3200, profile: { title: "Mr", lastName: "Mehta", email: "kabir.mehta@example.com", phone: "+91 98200 10002" } } },
  ],
  meridian: [
    { id: "rahul", label: "Rahul, Signature cardholder", claims: { sub: "mer-2001", firstName: "Rahul", segment: "STANDARD", eligibleFareTypes: [], pointsBalance: 18200, profile: { title: "Mr", lastName: "Iyer", email: "rahul.iyer@example.com", phone: "+91 98200 20001" } } },
    { id: "vikram", label: "Vikram, private banking, senior citizen", claims: { sub: "mer-2002", firstName: "Vikram", segment: "PRIVATE", eligibleFareTypes: ["SENIOR_CITIZEN"], pointsBalance: 96000, profile: { title: "Mr", lastName: "Malhotra", email: "vikram.malhotra@example.com", phone: "+91 98200 20002" } } },
  ],
  saffron: [
    { id: "meera", label: "Meera, Gold cardholder", claims: { sub: "saf-3001", firstName: "Meera", segment: "STANDARD", eligibleFareTypes: [], pointsBalance: 9600, profile: { title: "Ms", lastName: "Nair", email: "meera.nair@example.com", phone: "+91 98200 30001" } } },
    { id: "arjun", label: "Arjun, armed forces", claims: { sub: "saf-3002", firstName: "Arjun", segment: "STANDARD", eligibleFareTypes: ["ARMED_FORCES"], pointsBalance: 5400, profile: { title: "Capt", lastName: "Singh", email: "arjun.singh@example.com", phone: "+91 98200 30002" } } },
  ],
};
