/**
 * A stand-in hotel inventory for demos, until a hotel supplier is connected through the supplier
 * connector framework. Hotels are fictional and prices are deterministic, so a demo shows the
 * same stays every time.
 */

export interface HotelQuery { city: string; checkIn: string; checkOut: string; guests: number }

export interface HotelOffer {
  id: string;
  name: string;
  area: string;
  stars: number;
  rating: string;
  perNight: { amount: string; currency: "INR" };
  total: { amount: string; currency: "INR" };
  nights: number;
  perks: string[];
}

interface Stay { name: string; area: string; stars: number; rating: string; base: number; perks: string[] }

const CITY_AREAS: Record<string, [string, string, string]> = {
  DEL: ["Aerocity", "Connaught Place", "Saket"],
  BOM: ["Bandra West", "Andheri East", "Lower Parel"],
  BLR: ["Indiranagar", "MG Road", "Whitefield"],
  HYD: ["HITEC City", "Banjara Hills", "Gachibowli"],
  MAA: ["T Nagar", "Nungambakkam", "OMR"],
  CCU: ["Park Street", "Salt Lake", "New Town"],
  GOI: ["Candolim", "Panjim", "Palolem"],
  PNQ: ["Koregaon Park", "Hinjewadi", "Baner"],
  AMD: ["SG Highway", "Ashram Road", "Prahlad Nagar"],
  COK: ["Fort Kochi", "Marine Drive", "Kakkanad"],
  JAI: ["C-Scheme", "Amer Road", "Malviya Nagar"],
};

function staysFor(city: string): Stay[] {
  const [a, b, c] = CITY_AREAS[city]!;
  return [
    { name: `The Banyan ${a}`, area: a, stars: 5, rating: "4.6", base: 9800, perks: ["Breakfast included", "Free cancellation"] },
    { name: `Courtyard Lane ${b}`, area: b, stars: 4, rating: "4.4", base: 6200, perks: ["Breakfast included", "Pool"] },
    { name: `Nimbus Suites`, area: c, stars: 4, rating: "4.2", base: 4800, perks: ["Free cancellation", "Airport shuttle"] },
    { name: `Lantern Stay ${a}`, area: a, stars: 3, rating: "4.0", base: 3100, perks: ["Free Wi-Fi"] },
  ];
}

const DAY = 86_400_000;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

export class HotelQueryError extends Error {}

export function searchHotels(q: HotelQuery): HotelOffer[] {
  if (!CITY_AREAS[q.city]) throw new HotelQueryError("We don't have hotels for that city yet.");
  if (!ISO_DATE.test(q.checkIn) || !ISO_DATE.test(q.checkOut)) throw new HotelQueryError("Dates must be YYYY-MM-DD.");
  const nights = Math.round((Date.parse(q.checkOut) - Date.parse(q.checkIn)) / DAY);
  if (!(nights >= 1 && nights <= 30)) throw new HotelQueryError("A stay must be 1 to 30 nights.");
  const guests = Math.min(9, Math.max(1, Math.floor(q.guests || 1)));
  const rooms = Math.ceil(guests / 2);
  // Weekend nights cost a little more, like real hotel pricing.
  const dayOfWeek = new Date(`${q.checkIn}T00:00:00Z`).getUTCDay();
  const uplift = dayOfWeek === 5 || dayOfWeek === 6 ? 1.12 : 1;
  return staysFor(q.city).map((s, i) => {
    const perNight = Math.round((s.base * uplift * rooms) / 10) * 10;
    return {
      id: `${q.city}-${i + 1}`,
      name: s.name, area: s.area, stars: s.stars, rating: s.rating, perks: s.perks, nights,
      perNight: { amount: String(perNight), currency: "INR" },
      total: { amount: String(perNight * nights), currency: "INR" },
    };
  });
}
