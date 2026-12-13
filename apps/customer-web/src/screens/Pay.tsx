import { useEffect, useState } from "react";
import { api, SessionExpired, type Booking, type Contact, type Customer, type Experience, type PaymentChoice, type Points, type Quote, type Search, type Traveller } from "../api";
import { inr, number } from "../format";
import { cardAmount, pointsRange, pointsValue } from "../points";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  customer: Customer;
  search: Search;
  quote: Quote;
  travellers: Traveller[];
  contact: Contact;
  onBack: () => void;
  onStarted: (booking: Booking) => void;
  onSessionExpired: () => void;
  loadPoints?: typeof api.points;
  book?: typeof api.book;
}

type MethodId = "card" | "declined" | "upi";

/** Points plus pay: choose how many points, then how to pay the rest. */
export function Pay({ experience, customer, search, quote, travellers, contact, onBack, onStarted, onSessionExpired,
  loadPoints = api.points, book = api.book }: Props) {
  const price = Number(quote.price.amount);
  const pointsName = experience.branding.pointsName;
  const [points, setPoints] = useState<Points | null>(null);
  const [pointsDown, setPointsDown] = useState(false);
  const [use, setUse] = useState(0);
  const [method, setMethod] = useState<MethodId>("card");
  const [upi, setUpi] = useState(`${customer.firstName.toLowerCase()}@ok${customer.tenant}`);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    loadPoints()
      .then((p) => {
        setPoints(p);
        const range = pointsRange(p, Number(quote.price.amount));
        // Start halfway, a common choice, rounded to 100.
        if (range.usable) setUse(Math.max(range.min, Math.floor(range.max / 2 / 100) * 100));
      })
      .catch((e: unknown) => (e instanceof SessionExpired ? onSessionExpired() : setPointsDown(true)));
  }, [loadPoints, quote, onSessionExpired]);

  const rate = points ? Number(points.programme.rupeesPerPoint) : 0;
  const range = points ? pointsRange(points, price) : null;
  const toPay = cardAmount(price, use, rate);
  const bankName = experience.tenant.displayName;

  const payment = (): PaymentChoice =>
    method === "upi" ? { type: "UPI", token: upi.trim() }
      : { type: "CARD", token: method === "card" ? "tok_visa_4242" : "tok_visa_0002_declined" };

  const submit = async () => {
    setBusy(true);
    setError(null);
    try {
      const started = await book({ offerRef: quote.offerRef, search, expectedPrice: price, pointsToUse: use, payment: payment(), travellers, contact });
      onStarted(started);
    } catch (e) {
      if (e instanceof SessionExpired) onSessionExpired();
      else setError(e instanceof Error ? e.message : "Could not start the booking.");
      setBusy(false);
    }
  };

  return (
    <>
      <Header experience={experience} onBack={busy ? undefined : onBack} title="Pay" />
      <main className="checkout">
        <section className="card" aria-label={`Use ${pointsName}`}>
          <p className="section-title">Use your {pointsName}</p>
          {pointsDown && <p className="muted">{pointsName} are unavailable right now. You can pay in full below.</p>}
          {!points && !pointsDown && <div className="skeleton small-skel" />}
          {points && range && !range.usable && (
            <p className="muted">You have {number(points.available)} {pointsName}. You need at least {number(range.min)} to use them.</p>
          )}
          {points && range?.usable && (
            <>
              <p className="muted small">{number(points.available)} available · 1 = ₹{rate.toFixed(2)}</p>
              <input
                type="range" min={0} max={range.max} step={100} value={use}
                aria-label={`${pointsName} to use`}
                onChange={(e) => {
                  const v = Number(e.target.value);
                  setUse(v > 0 && v < range.min ? range.min : v);
                }}
              />
              <div className="points-row">
                <span><strong>{number(use)}</strong> {pointsName} = <strong>{inr(pointsValue(use, rate))}</strong></span>
                <span className="chips">
                  <button type="button" className="chip" onClick={() => setUse(0)}>None</button>
                  <button type="button" className="chip" onClick={() => setUse(range.max)}>Max</button>
                </span>
              </div>
            </>
          )}
        </section>

        {toPay > 0 && (
          <section className="card" aria-label="Pay the rest">
            <p className="section-title">Pay {inr(toPay)}</p>
            <div role="radiogroup" className="methods">
              <label className={method === "card" ? "method on" : "method"}>
                <input type="radio" name="method" checked={method === "card"} onChange={() => setMethod("card")} />
                <span>{bankName} card ending 4242</span>
              </label>
              <label className={method === "upi" ? "method on" : "method"}>
                <input type="radio" name="method" checked={method === "upi"} onChange={() => setMethod("upi")} />
                <span>UPI</span>
              </label>
              {method === "upi" && (
                <label className="input">
                  <span>UPI id</span>
                  <input value={upi} onChange={(e) => setUpi(e.target.value)} />
                </label>
              )}
              <label className={method === "declined" ? "method on" : "method"}>
                <input type="radio" name="method" checked={method === "declined"} onChange={() => setMethod("declined")} />
                <span>Demo: a card that will be declined</span>
              </label>
            </div>
          </section>
        )}

        <section className="card summary" aria-label="Price summary">
          <div className="sum-row"><span>Fare for {travellers.length} {travellers.length === 1 ? "traveller" : "travellers"}</span><span>{inr(price)}</span></div>
          {use > 0 && <div className="sum-row promo"><span>{number(use)} {pointsName}</span><span>−{inr(pointsValue(use, rate))}</span></div>}
          <div className="sum-row total"><span>To pay now</span><span>{inr(toPay)}</span></div>
          <p className="muted small">Points are only taken if the airline confirms. If anything fails, nothing is charged.</p>
        </section>

        {error && <p className="note" role="alert">{error}</p>}
        <div className="pay-bar">
          <div>
            <small className="muted">To pay</small>
            <strong>{inr(toPay)}</strong>
          </div>
          <button className="btn" disabled={busy || (method === "upi" && toPay > 0 && !upi.includes("@"))} onClick={submit}>
            {busy ? "Starting…" : toPay > 0 ? `Pay ${inr(toPay)}` : `Book with ${pointsName}`}
          </button>
        </div>
      </main>
    </>
  );
}
