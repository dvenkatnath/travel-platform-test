import type { WidgetProps } from "./context";
import { CITY } from "../format";

const CODES = Object.keys(CITY);

/** The one required widget: where, when, who. */
export function SearchWidget({ search, onSearchChange, onSubmit }: WidgetProps) {
  const set = (patch: Partial<typeof search>) => onSearchChange({ ...search, ...patch });
  const same = search.origin === search.destination;
  return (
    <section className="w-search card" aria-label="Search flights">
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (!same) onSubmit();
        }}
      >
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
        <div className="row2">
          <label className="field">
            <span className="eyebrow">Depart</span>
            <input type="date" value={search.departureDate} onChange={(e) => set({ departureDate: e.target.value })} aria-label="Departure date" />
          </label>
          <div className="field">
            <span className="eyebrow">Travellers</span>
            <div className="stepper">
              <button type="button" aria-label="Fewer adults" disabled={search.adults <= 1} onClick={() => set({ adults: search.adults - 1 })}>−</button>
              <span aria-live="polite">{search.adults} {search.adults === 1 ? "adult" : "adults"}</span>
              <button type="button" aria-label="More adults" disabled={search.adults >= 9} onClick={() => set({ adults: search.adults + 1 })}>+</button>
            </div>
          </div>
        </div>
        {same && <p className="note" role="alert">Pick two different cities.</p>}
        <button type="submit" className="search-btn" disabled={same}>Search flights</button>
      </form>
    </section>
  );
}
