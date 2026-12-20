import { useEffect, useState } from "react";
import { api, SessionExpired, type Experience, type Journey, type Results as ResultsData, type Search, type SortOrder } from "../api";
import { addDays, AIRLINE, CITY, dayLabel, duration, FARE_TYPE_LABEL, inr, time } from "../format";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  search: Search;
  onSearchChange: (s: Search) => void;
  onBack: () => void;
  onPick: (j: Journey) => void;
  onSessionExpired: () => void;
  /** The bank's points line for a price ("Up to ₹2,000 off with Aurora Points"), if any. */
  pointsLine?: (price: number) => string | null;
  /** Round trips: which flight this list is for, and the flight out once chosen. */
  leg?: { step: "out" | "back"; chosenOut?: string | undefined } | undefined;
  load?: typeof api.results;
}

type State = { kind: "loading" } | { kind: "error"; message: string } | { kind: "ready"; data: ResultsData };

const SORTS: Array<{ id: SortOrder; label: string }> = [
  { id: "RECOMMENDED", label: "Recommended" },
  { id: "CHEAPEST", label: "Cheapest" },
  { id: "FASTEST", label: "Fastest" },
  { id: "EARLIEST", label: "Earliest" },
];

export function Results({ experience, search, onSearchChange, onBack, onPick, onSessionExpired, pointsLine, leg, load = api.results }: Props) {
  const [sort, setSort] = useState<SortOrder>("RECOMMENDED");
  const [state, setState] = useState<State>({ kind: "loading" });
  /** Bumped by "Try again" to search again with the same search and sort. */
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let live = true;
    setState({ kind: "loading" });
    load(search, sort)
      .then((data) => live && setState({ kind: "ready", data }))
      .catch((e: unknown) => {
        if (!live) return;
        if (e instanceof SessionExpired) onSessionExpired();
        else setState({ kind: "error", message: e instanceof Error ? e.message : "Something went wrong." });
      });
    return () => { live = false; };
  }, [search, sort, attempt, load, onSessionExpired]);

  const summary = state.kind === "ready" ? state.data.summary : null;
  const sortValue = (id: SortOrder) =>
    !summary ? "" :
    id === "RECOMMENDED" ? inr(summary.recommendedPrice.amount) :
    id === "CHEAPEST" ? inr(summary.cheapestPrice.amount) :
    id === "FASTEST" ? duration(summary.fastestMinutes) : "";

  const travellers = search.adults === 1 ? "1 adult" : `${search.adults} adults`;

  return (
    <>
      <Header experience={experience} onBack={onBack} title={`${CITY[search.origin] ?? search.origin} to ${CITY[search.destination] ?? search.destination}`} />
      <main className="results">
        {leg && (
          <div className="leg-steps" aria-label="Round trip">
            <p className={leg.step === "out" ? "leg on" : "leg done"}>
              <span>1</span> {leg.step === "out" ? "Choose your flight out" : leg.chosenOut}
            </p>
            <p className={leg.step === "back" ? "leg on" : "leg"}><span>2</span> Choose your flight back</p>
          </div>
        )}
        <p className="muted sub">{dayLabel(search.departureDate)} · {travellers}</p>
        <div className="date-strip" role="group" aria-label="Change date">
          {[-2, -1, 0, 1, 2].map((d) => {
            const date = addDays(search.departureDate, d);
            return (
              <button key={d} className={d === 0 ? "date on" : "date"} aria-pressed={d === 0}
                onClick={() => d !== 0 && onSearchChange({ ...search, departureDate: date })}>
                {dayLabel(date)}
              </button>
            );
          })}
        </div>
        <div className="sorts" role="tablist" aria-label="Sort results">
          {SORTS.map((s) => (
            <button key={s.id} role="tab" aria-selected={sort === s.id} className={sort === s.id ? "sort on" : "sort"} onClick={() => setSort(s.id)}>
              <span>{s.label}</span>
              {sortValue(s.id) && <small>{sortValue(s.id)}</small>}
            </button>
          ))}
        </div>

        {state.kind === "loading" && (
          <div aria-busy="true" aria-label="Finding the best fares">
            <p className="muted">Comparing fares across suppliers…</p>
            {[0, 1, 2].map((i) => <div key={i} className="skeleton" />)}
          </div>
        )}
        {state.kind === "error" && (
          <div className="card empty" role="alert">
            <p>{state.message}</p>
            <button className="btn" onClick={() => setAttempt((n) => n + 1)}>Try again</button>
          </div>
        )}
        {state.kind === "ready" && state.data.journeys.length === 0 && (
          <div className="card empty"><p>No flights on this date. Try a nearby day above.</p></div>
        )}
        {state.kind === "ready" && state.data.journeys.length > 0 && (
          <JourneyList data={state.data} sort={sort} onPick={onPick} pointsLine={pointsLine} />
        )}
      </main>
    </>
  );
}

type PointsLine = ((price: number) => string | null) | undefined;

function JourneyList({ data, sort, onPick, pointsLine }: { data: ResultsData; sort: SortOrder; onPick: (j: Journey) => void; pointsLine: PointsLine }) {
  const pick = sort === "RECOMMENDED" && data.topPick ? data.journeys.find((j) => j.journeyKey === data.topPick!.journeyKey) : undefined;
  const rest = pick ? data.journeys.filter((j) => j !== pick) : data.journeys;
  return (
    <>
      {pick && (
        <section className="top-pick" aria-label="Top pick">
          <p className="eyebrow">Top pick for you</p>
          <JourneyCard journey={pick} onPick={onPick} pointsLine={pointsLine} />
          <ul className="reasons">
            {data.topPick!.reasons.map((r) => <li key={r}>{r}</li>)}
          </ul>
        </section>
      )}
      <p className="muted count">{data.count} flights</p>
      <ul className="journeys">
        {rest.map((j) => <li key={j.journeyKey}><JourneyCard journey={j} onPick={onPick} pointsLine={pointsLine} /></li>)}
      </ul>
    </>
  );
}

const BADGE_LABEL: Record<string, string> = { CHEAPEST: "Cheapest", FASTEST: "Fastest", PROMO: "Offer" };

export function JourneyCard({ journey, onPick, pointsLine }: { journey: Journey; onPick: (j: Journey) => void; pointsLine?: PointsLine }) {
  const first = journey.segments[0]!;
  const last = journey.segments[journey.segments.length - 1]!;
  const cheapest = journey.fares.reduce((a, b) => (Number(a.price.amount) <= Number(b.price.amount) ? a : b));
  const special = journey.fares.find((f) => f.fareType !== "PUBLISHED");
  const airline = AIRLINE[first.carrierCode] ?? first.carrierCode;
  const points = pointsLine?.(Number(journey.fromPrice.amount));
  return (
    <button className="journey card" onClick={() => onPick(journey)} aria-label={`${airline} ${time(first.departure)} to ${time(last.arrival)}, from ${inr(journey.fromPrice.amount)}`}>
      <div className="j-main">
        <div className="j-times">
          <span className="t">{time(first.departure)}</span>
          <span className="j-line"><small>{duration(journey.durationMinutes)}</small><i /><small>{journey.stops === 0 ? "Non-stop" : `${journey.stops} stop`}</small></span>
          <span className="t">{time(last.arrival)}</span>
        </div>
        <p className="muted j-air">{airline} · {journey.segments.map((s) => `${s.carrierCode} ${s.flightNumber}`).join(", ")}</p>
      </div>
      <div className="j-price">
        {cheapest.strikePrice && <s className="muted">{inr(cheapest.strikePrice.amount)}</s>}
        <strong>{inr(journey.fromPrice.amount)}</strong>
        <div className="badges">
          {journey.badges.filter((b) => b !== "RECOMMENDED").map((b) => <span key={b} className={`badge b-${b.toLowerCase()}`}>{BADGE_LABEL[b]}</span>)}
          {special && <span className="badge b-fare">{FARE_TYPE_LABEL[special.fareType] ?? special.fareType}</span>}
        </div>
        {cheapest.promotion && <small className="promo">{cheapest.promotion}</small>}
        {points && <small className="points-line">{points}</small>}
      </div>
    </button>
  );
}
