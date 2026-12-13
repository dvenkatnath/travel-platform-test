const inrFormat = new Intl.NumberFormat("en-IN", { maximumFractionDigits: 0 });

/** ₹12,345 in Indian digit grouping, no paise (customer prices are whole rupees). */
export const inr = (amount: string | number) => `₹${inrFormat.format(Math.round(Number(amount)))}`;

export const number = (n: number) => inrFormat.format(Math.round(n));

export const duration = (minutes: number) => {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return h === 0 ? `${m}m` : m === 0 ? `${h}h` : `${h}h ${m}m`;
};

/** Local time at the airport, as printed on the ticket: the offset in the timestamp is the airport's. */
export const time = (iso: string) => iso.slice(11, 16);

export const dayLabel = (isoDate: string) =>
  new Date(`${isoDate}T00:00:00`).toLocaleDateString("en-IN", { weekday: "short", day: "numeric", month: "short" });

export const addDays = (isoDate: string, days: number) => {
  const d = new Date(`${isoDate}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
};

export const FARE_TYPE_LABEL: Record<string, string> = {
  PUBLISHED: "Regular",
  STUDENT: "Student fare",
  SENIOR_CITIZEN: "Senior citizen fare",
  ARMED_FORCES: "Armed forces fare",
  CORPORATE: "Corporate fare",
  SME: "SME fare",
  DOCTORS_AND_NURSES: "Doctors and nurses fare",
};

/** Demo airport names; production reads these from the master content service. */
export const CITY: Record<string, string> = {
  DEL: "New Delhi", BOM: "Mumbai", BLR: "Bengaluru", HYD: "Hyderabad", MAA: "Chennai",
  CCU: "Kolkata", GOI: "Goa", PNQ: "Pune", AMD: "Ahmedabad", COK: "Kochi", JAI: "Jaipur",
};

export const AIRLINE: Record<string, string> = { K7: "Kestrel Air", M9: "Monsoon Airways", L5: "Lotus Jet", Q3: "Peacock Air" };
