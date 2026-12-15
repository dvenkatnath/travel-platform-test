/**
 * Supplier performance reports from a DEMO dataset.
 *
 * Until the reporting service reads bookings (each bank's database) and the supplier gateway's
 * call metrics into the analytics store, the console shows a generated history with the same
 * shape. It is deterministic (seeded by bank, supplier and day), so a demo shows the same
 * numbers every time, and every response says it is demo data.
 */

export type Product = "FLIGHTS" | "HOTELS";

interface SupplierProfile {
  id: string;
  name: string;
  product: Product;
  /** Share of the bank's daily bookings for this product. */
  weight: number;
  avgValue: number;
  marginPct: number;
  uptime: number;
  p50: number;
  p95: number;
  errorRate: number;
  ticketing: number;
  ticketingSeconds: number;
  priceChange: number;
  lookToBook: number;
}

/** Mock suppliers as deployed in the demo, plus two stand-in hotel suppliers. All fictional. */
const SUPPLIERS: SupplierProfile[] = [
  { id: "mock-airhub", name: "AirHub (mock)", product: "FLIGHTS", weight: 0.46, avgValue: 5650, marginPct: 3.6, uptime: 99.95, p50: 420, p95: 1150, errorRate: 0.4, ticketing: 99.2, ticketingSeconds: 9, priceChange: 1.8, lookToBook: 38 },
  { id: "mock-skyline", name: "Skyline Travel (mock)", product: "FLIGHTS", weight: 0.31, avgValue: 5420, marginPct: 4.4, uptime: 99.62, p50: 610, p95: 2300, errorRate: 1.6, ticketing: 97.9, ticketingSeconds: 21, priceChange: 4.9, lookToBook: 52 },
  { id: "mock-farebox", name: "FareBox (mock)", product: "FLIGHTS", weight: 0.23, avgValue: 6100, marginPct: 5.1, uptime: 99.81, p50: 520, p95: 1600, errorRate: 0.9, ticketing: 98.6, ticketingSeconds: 14, priceChange: 2.7, lookToBook: 45 },
  { id: "demo-staygrid", name: "StayGrid (demo)", product: "HOTELS", weight: 0.58, avgValue: 9800, marginPct: 12.5, uptime: 99.9, p50: 700, p95: 1900, errorRate: 0.7, ticketing: 99.4, ticketingSeconds: 6, priceChange: 3.1, lookToBook: 61 },
  { id: "demo-roomhub", name: "RoomHub (demo)", product: "HOTELS", weight: 0.42, avgValue: 8600, marginPct: 14.2, uptime: 99.4, p50: 950, p95: 3100, errorRate: 2.1, ticketing: 98.1, ticketingSeconds: 11, priceChange: 5.6, lookToBook: 74 },
];

/** Busiest domestic sectors, with a typical one-way fare. */
const SECTORS: Array<[string, string, number, number]> = [
  ["DEL", "BOM", 14, 5600], ["BOM", "DEL", 13, 5700], ["BLR", "DEL", 9, 6900], ["DEL", "BLR", 9, 6800], ["BOM", "BLR", 7, 4300],
  ["BLR", "BOM", 7, 4200], ["DEL", "HYD", 5, 5900], ["HYD", "DEL", 5, 6000], ["DEL", "GOI", 5, 6400], ["BOM", "GOI", 4, 3600],
  ["MAA", "DEL", 4, 7200], ["CCU", "DEL", 4, 6100], ["DEL", "CCU", 3, 6000], ["BLR", "MAA", 3, 2900], ["AMD", "DEL", 3, 4700],
  ["DEL", "JAI", 2, 3400], ["COK", "BOM", 2, 5100], ["PNQ", "DEL", 2, 5500],
];

/** Hotel destinations with a typical nightly rate and length of stay. */
const DESTINATIONS: Array<[string, number, number, number]> = [
  ["Goa", 16, 7800, 3.1], ["Mumbai", 13, 9400, 1.9], ["New Delhi", 12, 8200, 2.0], ["Bengaluru", 10, 7600, 2.2], ["Jaipur", 8, 6900, 2.4],
  ["Udaipur", 6, 11800, 2.3], ["Kochi", 5, 6200, 2.6], ["Hyderabad", 5, 6800, 1.8], ["Chennai", 4, 6500, 1.9], ["Rishikesh", 4, 5200, 2.7],
  ["Shimla", 3, 5900, 2.5], ["Pune", 3, 6100, 1.6],
];

/** Daily bookings per bank at full volume (flights, hotels). */
const BANK_SCALE: Record<string, [number, number]> = { aurora: [120, 34], meridian: [85, 22], saffron: [150, 41] };

const FAILURES: Array<[string, number]> = [
  ["Price changed at checkout", 0.42], ["Payment declined", 0.27], ["Airline or hotel refused", 0.14], ["Customer abandoned payment", 0.12], ["Technical error", 0.05],
];

function hash(text: string): number {
  let h = 2166136261;
  for (let i = 0; i < text.length; i++) h = Math.imul(h ^ text.charCodeAt(i), 16777619);
  return h >>> 0;
}

/** A number in [0, 1) that is always the same for the same key. */
const noise = (key: string) => {
  let t = (hash(key) + 0x6d2b79f5) >>> 0;
  t = Math.imul(t ^ (t >>> 15), t | 1);
  t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
};

const DAY = 86_400_000;
const isoDay = (ms: number) => new Date(ms).toISOString().slice(0, 10);
const round = (n: number, dp = 0) => Number(n.toFixed(dp));

interface Day { date: string; supplier: SupplierProfile; bookings: number; searches: number; value: number; margin: number; failed: number; down: boolean }

function days(tenant: string, endMs: number, count: number, offset: number): Day[] {
  const scale = BANK_SCALE[tenant] ?? [60, 15];
  const out: Day[] = [];
  for (let d = count - 1 + offset; d >= offset; d--) {
    const ms = endMs - d * DAY;
    const date = isoDay(ms);
    const weekday = new Date(ms).getUTCDay();
    // Fridays and Sundays are busier; volume has grown about 0.3% a day.
    const season = (weekday === 5 || weekday === 0 ? 1.18 : weekday === 2 ? 0.9 : 1) * (1 - d * 0.003);
    for (const s of SUPPLIERS) {
      const base = (s.product === "FLIGHTS" ? scale[0] : scale[1]) * s.weight * season;
      // A rare bad day for the least reliable suppliers shows up as lower uptime and volume.
      const down = noise(`${tenant}|${s.id}|${date}|down`) < (100 - s.uptime) * 0.35;
      const bookings = Math.max(0, Math.round(base * (0.8 + 0.4 * noise(`${tenant}|${s.id}|${date}|n`)) * (down ? 0.55 : 1)));
      const avg = s.avgValue * (0.92 + 0.16 * noise(`${tenant}|${s.id}|${date}|v`));
      const value = bookings * avg;
      const margin = value * (s.marginPct / 100) * (0.9 + 0.2 * noise(`${tenant}|${s.id}|${date}|m`));
      const failed = Math.round(bookings * (0.04 + s.errorRate / 100 + (down ? 0.08 : 0)));
      out.push({ date, supplier: s, bookings, searches: bookings * s.lookToBook, value, margin, failed, down });
    }
  }
  return out;
}

export interface ReportQuery { tenants: string[]; days: number; product: Product | "ALL"; now: number; health?: Record<string, string> }

export function supplierReport(q: ReportQuery) {
  const span = [7, 30, 90].includes(q.days) ? q.days : 30;
  const end = Math.floor(q.now / DAY) * DAY - DAY; // up to yesterday
  const keep = (d: Day) => q.product === "ALL" || d.supplier.product === q.product;
  const current = q.tenants.flatMap((t) => days(t, end, span, 0)).filter(keep);
  const previous = q.tenants.flatMap((t) => days(t, end, span, span)).filter(keep);

  const sum = (list: Day[], f: (d: Day) => number) => list.reduce((a, d) => a + f(d), 0);
  const totals = (list: Day[]) => {
    const bookings = sum(list, (d) => d.bookings);
    const value = sum(list, (d) => d.value);
    const margin = sum(list, (d) => d.margin);
    const searches = sum(list, (d) => d.searches);
    const failed = sum(list, (d) => d.failed);
    return {
      bookings, value: round(value), margin: round(margin), marginPct: value ? round((margin / value) * 100, 2) : 0,
      avgValue: bookings ? round(value / bookings) : 0, conversionPct: searches ? round((bookings / searches) * 100, 2) : 0,
      failedPct: bookings + failed ? round((failed / (bookings + failed)) * 100, 1) : 0,
    };
  };
  const now = totals(current);
  const before = totals(previous);
  const change = (a: number, b: number) => (b ? round(((a - b) / b) * 100, 1) : null);

  const byDate = new Map<string, { date: string; bookings: number; value: number; margin: number }>();
  for (const d of current) {
    const row = byDate.get(d.date) ?? { date: d.date, bookings: 0, value: 0, margin: 0 };
    row.bookings += d.bookings; row.value += d.value; row.margin += d.margin;
    byDate.set(d.date, row);
  }

  const suppliers = SUPPLIERS.filter((s) => q.product === "ALL" || s.product === q.product).map((s) => {
    const mine = current.filter((d) => d.supplier === s);
    const t = totals(mine);
    const badDays = mine.filter((d) => d.down).length / Math.max(1, q.tenants.length);
    const uptime = Math.min(99.99, s.uptime + 0.15 - (badDays / span) * 3.5 * (100 - s.uptime));
    const jitter = (k: string, spread: number) => 1 - spread / 2 + spread * noise(`${q.tenants.join()}|${s.id}|${span}|${k}`);
    return {
      id: s.id, name: s.name, product: s.product, bookings: t.bookings, value: t.value, margin: t.margin, marginPct: t.marginPct,
      share: now.value ? round((t.value / now.value) * 100, 1) : 0,
      valueChangePct: change(t.value, totals(previous.filter((d) => d.supplier === s)).value),
      uptimePct: round(uptime, 2), p50Ms: Math.round(s.p50 * jitter("p50", 0.1)), p95Ms: Math.round(s.p95 * jitter("p95", 0.16)),
      errorPct: round(s.errorRate * jitter("err", 0.3), 2), confirmPct: round(s.ticketing * jitter("tkt", 0.004), 1),
      confirmSeconds: Math.round(s.ticketingSeconds * jitter("tks", 0.3)), priceChangePct: round(s.priceChange * jitter("pc", 0.3), 1),
      lookToBook: Math.round(s.lookToBook * jitter("ltb", 0.2)), healthNow: q.health?.[s.id] ?? null,
    };
  }).sort((a, b) => b.value - a.value);

  const flightBookings = sum(current.filter((d) => d.supplier.product === "FLIGHTS"), (d) => d.bookings);
  const flightSuppliers = suppliers.filter((s) => s.product === "FLIGHTS");
  const sectorWeight = SECTORS.reduce((a, s) => a + s[2], 0);
  const sectors = q.product === "HOTELS" ? [] : SECTORS.map(([o, dst, w, fare]) => {
    const k = `${q.tenants.join()}|${o}-${dst}|${span}`;
    const bookings = Math.round(flightBookings * (w / sectorWeight) * (0.8 + 0.4 * noise(k)));
    const avgFare = Math.round(fare * (0.94 + 0.12 * noise(`${k}|f`)));
    return { origin: o, destination: dst, bookings, value: bookings * avgFare, avgFare,
      topSupplier: flightSuppliers[Math.floor(noise(`${k}|s`) * Math.min(2, flightSuppliers.length))]?.name ?? null };
  }).sort((a, b) => b.bookings - a.bookings).slice(0, 10);

  const hotelBookings = sum(current.filter((d) => d.supplier.product === "HOTELS"), (d) => d.bookings);
  const hotelSuppliers = suppliers.filter((s) => s.product === "HOTELS");
  const destWeight = DESTINATIONS.reduce((a, s) => a + s[1], 0);
  const destinations = q.product === "FLIGHTS" ? [] : DESTINATIONS.map(([city, w, adr, nights]) => {
    const k = `${q.tenants.join()}|${city}|${span}`;
    const bookings = Math.round(hotelBookings * (w / destWeight) * (0.8 + 0.4 * noise(k)));
    const roomNights = Math.round(bookings * nights);
    const rate = Math.round(adr * (0.93 + 0.14 * noise(`${k}|r`)));
    return { city, bookings, roomNights, value: roomNights * rate, avgNightlyRate: rate,
      topSupplier: hotelSuppliers[Math.floor(noise(`${k}|s`) * hotelSuppliers.length)]?.name ?? null };
  }).sort((a, b) => b.value - a.value).slice(0, 10);

  const failedTotal = sum(current, (d) => d.failed);
  const pointsShare = round(18 + 8 * noise(`${q.tenants.join()}|${span}|pts`), 1);

  return {
    demoData: true,
    note: "Demo data: a generated history in the shape the reporting service will deliver from bookings and supplier call metrics.",
    period: { days: span, from: isoDay(end - (span - 1) * DAY), to: isoDay(end) },
    product: q.product,
    totals: { ...now, valueChangePct: change(now.value, before.value), bookingsChangePct: change(now.bookings, before.bookings),
      marginChangePct: change(now.margin, before.margin), pointsValuePct: pointsShare },
    daily: [...byDate.values()].map((r) => ({ date: r.date, bookings: r.bookings, value: round(r.value), margin: round(r.margin) })),
    suppliers, sectors, destinations,
    failures: FAILURES.map(([reason, w]) => ({ reason, count: Math.round(failedTotal * w) })),
  };
}
