import { useEffect, useState } from "react";
import { api, SessionExpired, type Experience, type Hotel, type HotelSearch } from "../api";
import { CITY, dayLabel, inr } from "../format";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  /** Filled in from the flight just booked; the customer can change any of it. */
  initial: HotelSearch;
  onBack: () => void;
  onSessionExpired: () => void;
  pointsLine?: (price: number) => string | null;
  load?: typeof api.hotels;
}

type State = { kind: "loading" } | { kind: "error"; message: string } | { kind: "ready"; hotels: Hotel[]; note: string };

/** Hotel search, opened from the booking confirmation with the trip's city and dates. */
export function Hotels({ experience, initial, onBack, onSessionExpired, pointsLine, load = api.hotels }: Props) {
  const [form, setForm] = useState<HotelSearch>(initial);
  const [query, setQuery] = useState<HotelSearch>(initial);
  const [state, setState] = useState<State>({ kind: "loading" });
  const [picked, setPicked] = useState<string | null>(null);
  const badDates = form.checkOut <= form.checkIn;

  useEffect(() => {
    let live = true;
    setState({ kind: "loading" });
    load(query)
      .then((r) => live && setState({ kind: "ready", hotels: r.hotels, note: r.note }))
      .catch((e: unknown) => {
        if (!live) return;
        if (e instanceof SessionExpired) onSessionExpired();
        else setState({ kind: "error", message: e instanceof Error ? e.message : "Could not load hotels." });
      });
    return () => { live = false; };
  }, [query, load, onSessionExpired]);

  const set = (patch: Partial<HotelSearch>) => setForm((f) => ({ ...f, ...patch }));

  return (
    <>
      <Header experience={experience} onBack={onBack} title={`Hotels in ${CITY[query.city] ?? query.city}`} />
      <main className="results">
        <form className="card hotel-form" aria-label="Search hotels"
          onSubmit={(e) => { e.preventDefault(); if (!badDates) { setPicked(null); setQuery(form); } }}>
          <label className="input">
            <span>City</span>
            <select value={form.city} onChange={(e) => set({ city: e.target.value })}>
              {Object.keys(CITY).map((c) => <option key={c} value={c}>{CITY[c]}</option>)}
            </select>
          </label>
          <div className="form-row">
            <label className="input">
              <span>Check-in</span>
              <input type="date" value={form.checkIn} onChange={(e) => set({ checkIn: e.target.value })} />
            </label>
            <label className="input">
              <span>Check-out</span>
              <input type="date" value={form.checkOut} min={form.checkIn} onChange={(e) => set({ checkOut: e.target.value })} />
            </label>
          </div>
          <label className="input">
            <span>Guests</span>
            <input type="number" min={1} max={9} value={form.guests} onChange={(e) => set({ guests: Math.max(1, Math.min(9, Number(e.target.value) || 1)) })} />
          </label>
          {badDates && <p className="note" role="alert">Check-out must be after check-in.</p>}
          <button className="btn" type="submit" disabled={badDates}>Search hotels</button>
        </form>

        <p className="muted sub">{dayLabel(query.checkIn)} to {dayLabel(query.checkOut)} · {query.guests} {query.guests === 1 ? "guest" : "guests"}</p>
        {state.kind === "loading" && <div aria-busy="true" aria-label="Finding hotels">{[0, 1].map((i) => <div key={i} className="skeleton" />)}</div>}
        {state.kind === "error" && <div className="card empty" role="alert"><p>{state.message}</p></div>}
        {state.kind === "ready" && (
          <>
            <ul className="journeys">
              {state.hotels.map((h) => (
                <li key={h.id}>
                  <div className="card hotel">
                    <div className="j-main">
                      <p className="section-title">{h.name}</p>
                      <p className="muted small">{"★".repeat(h.stars)} · {h.area} · Guests rate {h.rating}</p>
                      <p className="small">{h.perks.join(" · ")}</p>
                    </div>
                    <div className="j-price">
                      <strong>{inr(h.total.amount)}</strong>
                      <small className="muted">{inr(h.perNight.amount)} a night · {h.nights} {h.nights === 1 ? "night" : "nights"}</small>
                      {pointsLine?.(Number(h.total.amount)) && <small className="points-line">{pointsLine(Number(h.total.amount))}</small>}
                      <button className="btn small-btn" onClick={() => setPicked(h.id)}>Select</button>
                    </div>
                  </div>
                  {picked === h.id && (
                    <p className="note" role="status">Hotel booking is coming in the next release. Your dates are saved here for when it does.</p>
                  )}
                </li>
              ))}
            </ul>
            <p className="muted small">{state.note}</p>
          </>
        )}
      </main>
    </>
  );
}
