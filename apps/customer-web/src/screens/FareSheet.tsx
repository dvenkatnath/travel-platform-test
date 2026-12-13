import { useState } from "react";
import type { Fare, Journey } from "../api";
import { AIRLINE, FARE_TYPE_LABEL, inr, time } from "../format";

interface Props {
  journey: Journey;
  onClose: () => void;
  onContinue: (fare: Fare) => void;
  /** The bank's points line for a price ("Earn 450 Meridian Miles"), if any. */
  pointsLine?: (price: number) => string | null;
  /** Round trips: "Continue" picks the flight back next. */
  continueLabel?: string;
}

/** Fare choice for one journey: each fare family with what it includes, cheapest first. */
export function FareSheet({ journey, onClose, onContinue, pointsLine, continueLabel = "Continue" }: Props) {
  const fares = [...journey.fares].sort((a, b) => Number(a.price.amount) - Number(b.price.amount));
  const [chosen, setChosen] = useState(fares[0]!.offerRef);
  const fare = fares.find((f) => f.offerRef === chosen)!;
  const first = journey.segments[0]!;
  const last = journey.segments[journey.segments.length - 1]!;
  return (
    <div className="scrim" onClick={onClose}>
      <div className="sheet" role="dialog" aria-modal="true" aria-label="Choose your fare" onClick={(e) => e.stopPropagation()}>
        <div className="grab" />
        <p className="section-title">Choose your fare</p>
        <p className="muted">
          {AIRLINE[first.carrierCode] ?? first.carrierCode} · {first.origin} {time(first.departure)} to {last.destination} {time(last.arrival)}
        </p>
        <div className="fares" role="radiogroup" aria-label="Fares">
          {fares.map((f) => (
            <label key={f.offerRef} className={f.offerRef === chosen ? "fare on" : "fare"}>
              <input type="radio" name="fare" checked={f.offerRef === chosen} onChange={() => setChosen(f.offerRef)} />
              <span className="fare-head">
                <strong>{f.fareFamily}</strong>
                {f.fareType !== "PUBLISHED" && <span className="badge b-fare">{FARE_TYPE_LABEL[f.fareType] ?? f.fareType}</span>}
              </span>
              <span className="fare-price">
                {f.strikePrice && <s className="muted">{inr(f.strikePrice.amount)}</s>} <strong>{inr(f.price.amount)}</strong>
              </span>
              <ul className="fare-incl">
                <li>{f.checkedBaggageKg > 0 ? `${f.checkedBaggageKg} kg checked bag` : "Cabin bag only"}</li>
                <li>{f.refundable ? "Refundable" : "Non-refundable"}</li>
                {f.seatsLeft <= 5 && <li className="warn">{f.seatsLeft} seats left at this price</li>}
                {f.promotion && <li className="promo">{f.promotion}</li>}
                {pointsLine?.(Number(f.price.amount)) && <li className="points-line">{pointsLine(Number(f.price.amount))}</li>}
              </ul>
            </label>
          ))}
        </div>
        <div className="sheet-bar">
          <div>
            <small className="muted">Total</small>
            <strong>{inr(fare.price.amount)}</strong>
          </div>
          <button className="btn" onClick={() => onContinue(fare)}>{continueLabel}</button>
        </div>
      </div>
    </div>
  );
}
