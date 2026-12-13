import type { HandoffClaims } from "./handoff.ts";

/** Fictional demo customers the mock bank login offers, so a demo can show personalisation. */
export interface Persona {
  id: string;
  label: string;
  claims: Omit<HandoffClaims, "bank" | "exp">;
}

export const PERSONAS: Record<string, Persona[]> = {
  aurora: [
    { id: "asha", label: "Asha, Infinite cardholder", claims: { sub: "aur-1001", firstName: "Asha", segment: "INFINITE", eligibleFareTypes: [], pointsBalance: 42500 } },
    { id: "kabir", label: "Kabir, student", claims: { sub: "aur-1002", firstName: "Kabir", segment: "STANDARD", eligibleFareTypes: ["STUDENT"], pointsBalance: 3200 } },
  ],
  meridian: [
    { id: "rahul", label: "Rahul, Signature cardholder", claims: { sub: "mer-2001", firstName: "Rahul", segment: "STANDARD", eligibleFareTypes: [], pointsBalance: 18200 } },
    { id: "vikram", label: "Vikram, private banking, senior citizen", claims: { sub: "mer-2002", firstName: "Vikram", segment: "PRIVATE", eligibleFareTypes: ["SENIOR_CITIZEN"], pointsBalance: 96000 } },
  ],
  saffron: [
    { id: "meera", label: "Meera, Gold cardholder", claims: { sub: "saf-3001", firstName: "Meera", segment: "STANDARD", eligibleFareTypes: [], pointsBalance: 9600 } },
    { id: "arjun", label: "Arjun, armed forces", claims: { sub: "saf-3002", firstName: "Arjun", segment: "STANDARD", eligibleFareTypes: ["ARMED_FORCES"], pointsBalance: 5400 } },
  ],
};
