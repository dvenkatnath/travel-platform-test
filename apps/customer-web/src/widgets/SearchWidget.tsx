import type { WidgetProps } from "./context";
import { outboundSearch } from "../api";
import { addDays, CITY } from "../format";

const CODES = Object.keys(CITY);

/** The one required widget: where, when, who. */
export function SearchWidget({ search, onSearchChange, onSubmit }: WidgetProps) {
  const set = (patch: Partial<typeof search>) => onSearchChange({ ...search, ...patch });
  const same = search.origin === search.destination;
  const round = Boolean(search.returnDate);
  const backTooEarly = round && search.returnDate! < search.departureDate;
  const blocked = same || backTooEarly;
  return (
    <section className="w-search card" aria-label="Search flights">
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (!blocked) onSubmit();
        }}
      >
        <div className="trip-type" role="radiogroup" aria-label="Trip type">
          <label className={round ? "seg" : "seg on"}>
            <input type="radio" name="trip" checked={!round} onChange={() => onSearchChange(outboundSearch(search))} />
            One way
          </label>
          <label className={round ? "seg on" : "seg"}>
            <input type="radio" name="trip" checked={round} onChange={() => set({ returnDate: addDays(search.departureDate, 3) })} />
            Round trip
          </label>
        </div>
        <div className="route">
          <label className="field">
            <span className="eyebrow">From</span>
            <select value={search.origin} onChange={(e) => set({ origin: e.target.value })} aria-label="From">
              {CODES.map((c) => <option key={c} value={c}>{CITY[c]} ({c})</option>)}
            </select>
          </label>
          <button
            type="button"
            className="swap"
            aria-label="Swap origin and destination"
            onClick={() => set({ origin: search.destination, destination: search.origin })}
          >
            ⇄
          </button>
          <label className="field">
            <span className="eyebrow">To</span>
            <select value={search.destination} onChange={(e) => set({ destination: e.target.value })} aria-label="To">
              {CODES.map((c) => <option key={c} value={c}>{CITY[c]} ({c})</option>)}
            </select>
          </label>
        </div>
        <div className={round ? "row2 three" : "row2"}>
          <label className="field">
            <span className="eyebrow">Depart</span>
            <input type="date" value={search.departureDate} aria-label="Departure date"
              onChange={(e) => {
                const departureDate = e.target.value;
                // Keep the return on or after the new departure.
                set(round && search.returnDate! < departureDate ? { departureDate, returnDate: departureDate } : { departureDate });
              }} />
          </label>
          {round && (
            <label className="field">
              <span className="eyebrow">Return</span>
              <input type="date" value={search.returnDate} min={search.departureDate} aria-label="Return date"
                onChange={(e) => set({ returnDate: e.target.value })} />
            </label>
          )}
          <div className="field travellers">
            <span className="eyebrow">Travellers</span>
            <div className="stepper">
              <button type="button" aria-label="Fewer adults" disabled={search.adults <= 1} onClick={() => set({ adults: search.adults - 1 })}>−</button>
              <span aria-live="polite">{search.adults} {search.adults === 1 ? "adult" : "adults"}</span>
              <button type="button" aria-label="More adults" disabled={search.adults >= 9} onClick={() => set({ adults: search.adults + 1 })}>+</button>
            </div>
          </div>
        </div>
        {same && <p className="note" role="alert">Pick two different cities.</p>}
        {backTooEarly && <p className="note" role="alert">The return date must be on or after the departure date.</p>}
        <button type="submit" className="search-btn" disabled={blocked}>Search flights</button>
      </form>
    </section>
  );
}
