import type { Booking, Experience } from "../api";
import { AIRLINE, CITY, dayLabel, inr, number, time } from "../format";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  booking: Booking;
  onHome: () => void;
  onRetry: () => void;
}

/** Confirmation, or a plain explanation of what went wrong and that nothing was charged. */
export function Done({ experience, booking, onHome, onRetry }: Props) {
  const pointsName = experience.branding.pointsName;
  if (booking.status === "FAILED") {
    return (
      <>
        <Header experience={experience} title="Booking not completed" />
        <main className="checkout">
          <section className="card result fail" role="alert">
            <p className="section-title">We couldn’t book this trip</p>
            <p>{booking.failure?.message}</p>
            {booking.pointsUsed > 0 && <p className="muted small">Your {pointsName} were returned.</p>}
            <p className="muted small">Reference {booking.id}</p>
          </section>
          <div className="actions">
            <button className="btn" onClick={onRetry}>Choose another flight</button>
            <button className="btn ghost" onClick={onHome}>Home</button>
          </div>
        </main>
      </>
    );
  }
  const first = booking.segments?.[0];
  const last = booking.segments?.[booking.segments.length - 1];
  return (
    <>
      <Header experience={experience} title="Booked" />
      <main className="checkout">
        <section className="card result ok" aria-label="Booking confirmed">
          <p className="eyebrow">Airline reference (PNR)</p>
          <p className="pnr">{booking.pnr}</p>
          {first && last && (
            <p>
              {CITY[first.origin] ?? first.origin} {time(first.departure)} → {CITY[last.destination] ?? last.destination} {time(last.arrival)}
              <br />
              <span className="muted small">
                {dayLabel(booking.search.departureDate)} · {AIRLINE[first.carrierCode] ?? first.carrierCode} {first.flightNumber} · {booking.fareFamily}
              </span>
            </p>
          )}
          <ul className="names">
            {booking.travellers.map((t, i) => <li key={i}>{t.name}</li>)}
          </ul>
        </section>
        <section className="card summary" aria-label="What you paid">
          <div className="sum-row"><span>Fare</span><span>{inr(booking.price.amount)}</span></div>
          {booking.pointsUsed > 0 && (
            <div className="sum-row promo"><span>{number(booking.pointsUsed)} {pointsName}</span><span>−{inr(booking.pointsValue.amount)}</span></div>
          )}
          {booking.cardAmount && Number(booking.cardAmount.amount) > 0 && (
            <div className="sum-row total"><span>Paid by {booking.paymentLabel}</span><span>{inr(booking.cardAmount.amount)}</span></div>
          )}
          <p className="muted small">Ticket sent to your email. Reference {booking.id}.</p>
        </section>
        <div className="actions">
          <button className="btn" onClick={onHome}>Done</button>
        </div>
      </main>
    </>
  );
}
