import type { WidgetProps } from "./context";
import { CITY, dayLabel } from "../format";

export function Trips({ trips }: WidgetProps) {
  const upcoming = (trips ?? []).filter((t) => t.status === "CONFIRMED" && t.search.departureDate >= new Date().toISOString().slice(0, 10));
  return (
    <section className="w-trips card" aria-label="Your trips">
      <p className="section-title">Your trips</p>
      {upcoming.length === 0 ? (
        <p className="muted">No upcoming trips yet. Bookings you make here show up in this space.</p>
      ) : (
        <ul className="trip-list">
          {upcoming.slice(0, 3).map((t) => (
            <li key={t.id}>
              <span>
                <strong>{CITY[t.search.origin] ?? t.search.origin} → {CITY[t.search.destination] ?? t.search.destination}</strong>
                <br />
                <span className="muted small">{dayLabel(t.search.departureDate)} · {t.travellers.length} {t.travellers.length === 1 ? "traveller" : "travellers"}</span>
              </span>
              <span className="pnr-chip">{t.pnr}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
