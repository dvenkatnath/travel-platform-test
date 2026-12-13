import type { Booking, Experience, HotelSearch, Points, Segment } from "../api";
import { addDays, AIRLINE, CITY, dayLabel, inr, number, time } from "../format";
import { earnPoints } from "../points";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  booking: Booking;
  onHome: () => void;
  onRetry: () => void;
  /** Opens hotel search with the trip's city and dates filled in. */
  onHotels?: (search: HotelSearch) => void;
  points?: Points | null;
}

/**
 * The stay that fits the trip: check in on the day the outbound flight lands, check out on the
 * day the return flight leaves (or two nights later for a one-way trip).
 */
export function hotelSearchFor(booking: Booking): HotelSearch | null {
  const last = booking.segments?.[booking.segments.length - 1];
  if (!last) return null;
  const checkIn = last.arrival.slice(0, 10);
  const back = booking.returnLeg?.search.departureDate;
  return {
    city: last.destination,
    checkIn,
    checkOut: back && back > checkIn ? back : addDays(checkIn, 2),
    guests: booking.search.adults + (booking.search.children ?? 0),
  };
}

function Leg({ segments, date, label, pnr, fareFamily }: { segments: Segment[]; date: string; label?: string | undefined; pnr?: string | null | undefined; fareFamily: string | null }) {
  const first = segments[0];
  const last = segments[segments.length - 1];
  if (!first || !last) return null;
  return (
    <p>
      {label && <span className="eyebrow">{label}{pnr ? ` · PNR ${pnr}` : ""}<br /></span>}
      {CITY[first.origin] ?? first.origin} {time(first.departure)} → {CITY[last.destination] ?? last.destination} {time(last.arrival)}
      <br />
      <span className="muted small">
        {dayLabel(date)} · {AIRLINE[first.carrierCode] ?? first.carrierCode} {first.flightNumber} · {fareFamily}
      </span>
    </p>
  );
}

/** Confirmation, or a plain explanation of what went wrong and that nothing was charged. */
export function Done({ experience, booking, onHome, onRetry, onHotels, points }: Props) {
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
  const back = booking.returnLeg;
  const stay = hotelSearchFor(booking);
  const display = experience.branding.pointsDisplay;
  const paid = booking.cardAmount ? Number(booking.cardAmount.amount) : 0;
  const earned = display?.mode === "EARN" && points
    ? earnPoints(paid, Number(display.earnPercent), Number(points.programme.rupeesPerPoint)) : 0;
  return (
    <>
      <Header experience={experience} title="Booked" />
      <main className="checkout">
        <section className="card result ok" aria-label="Booking confirmed">
          <p className="eyebrow">{back ? "Airline references (PNR)" : "Airline reference (PNR)"}</p>
          <p className={back ? "pnr pnr-two" : "pnr"}>{booking.pnr}{back?.pnr ? ` · ${back.pnr}` : ""}</p>
          {booking.segments && (
            <Leg segments={booking.segments} date={booking.search.departureDate} fareFamily={booking.fareFamily}
              label={back ? "Flight out" : undefined} pnr={back ? booking.pnr : undefined} />
          )}
          {back?.segments && (
            <Leg segments={back.segments} date={back.search.departureDate} fareFamily={back.fareFamily} label="Flight back" pnr={back.pnr} />
          )}
          <ul className="names">
            {booking.travellers.map((t, i) => <li key={i}>{t.name}</li>)}
          </ul>
        </section>
        <section className="card summary" aria-label="What you paid">
          {back && booking.outboundPrice ? (
            <>
              <div className="sum-row"><span>Flight out</span><span>{inr(booking.outboundPrice.amount)}</span></div>
              <div className="sum-row"><span>Flight back</span><span>{inr(back.price.amount)}</span></div>
            </>
          ) : (
            <div className="sum-row"><span>Fare</span><span>{inr(booking.price.amount)}</span></div>
          )}
          {booking.pointsUsed > 0 && (
            <div className="sum-row promo"><span>{number(booking.pointsUsed)} {pointsName}</span><span>−{inr(booking.pointsValue.amount)}</span></div>
          )}
          {booking.cardAmount && Number(booking.cardAmount.amount) > 0 && (
            <div className="sum-row total"><span>Paid by {booking.paymentLabel}</span><span>{inr(booking.cardAmount.amount)}</span></div>
          )}
          {earned > 0 && (
            <div className="sum-row earn"><span>{pointsName} you’ll earn</span><span>{number(earned)}</span></div>
          )}
          <p className="muted small">
            {earned > 0 ? `${pointsName} are credited by ${experience.tenant.displayName} after you fly. ` : ""}
            Ticket sent to your email. Reference {booking.id}.
          </p>
        </section>
        {stay && onHotels && (
          <section className="card nudge" aria-label="Book a hotel">
            <p className="eyebrow">Next: where you’ll stay</p>
            <p className="section-title">Need a hotel in {CITY[stay.city] ?? stay.city}?</p>
            <p className="muted small">
              {dayLabel(stay.checkIn)} to {dayLabel(stay.checkOut)} · {stay.guests} {stay.guests === 1 ? "guest" : "guests"}
              {back ? ", matched to your flights" : ", from the day you land"}
            </p>
            <button className="btn" onClick={() => onHotels(stay)}>Find hotels</button>
          </section>
        )}
        <div className="actions">
          <button className="btn" onClick={onHome}>Done</button>
        </div>
      </main>
    </>
  );
}
