import { useEffect } from "react";
import { api, SessionExpired, type Booking, type BookingStep, type Experience } from "../api";
import { Header } from "./Header";

const STEPS: Array<{ step: BookingStep; label: string }> = [
  { step: "PRICE_CHECKED", label: "Confirming the price" },
  { step: "POINTS_HELD", label: "Holding your points" },
  { step: "PAYMENT_AUTHORIZED", label: "Authorising payment" },
  { step: "TICKETED", label: "Booking with the airline" },
  { step: "DONE", label: "Sending your ticket" },
];
const ORDER: BookingStep[] = ["RECEIVED", ...STEPS.map((s) => s.step)];

interface Props {
  experience: Experience;
  booking: Booking;
  onUpdate: (booking: Booking) => void;
  onSessionExpired: () => void;
  load?: typeof api.booking;
  intervalMs?: number;
}

/** Follows the booking saga until it settles. Customers are told not to close the app. */
export function Processing({ experience, booking, onUpdate, onSessionExpired, load = api.booking, intervalMs = 800 }: Props) {
  useEffect(() => {
    if (booking.status !== "PENDING") return;
    const timer = setTimeout(() => {
      load(booking.id)
        .then(onUpdate)
        .catch((e: unknown) => (e instanceof SessionExpired ? onSessionExpired() : onUpdate({ ...booking })));
    }, intervalMs);
    return () => clearTimeout(timer);
  }, [booking, load, onUpdate, onSessionExpired, intervalMs]);

  // An airline that is slow to issue the ticket keeps "Booking with the airline" as the current step.
  const waitingForAirline = booking.step === "TICKET_PENDING";
  const reached = ORDER.indexOf(waitingForAirline ? "PAYMENT_AUTHORIZED" : booking.step);
  return (
    <>
      <Header experience={experience} title="Booking your trip" />
      <main className="checkout processing" aria-busy="true">
        <p className="greet small-greet">Hold on a moment…</p>
        <ol className="steps">
          {STEPS.map((s, i) => {
            const state = reached > i ? "done" : reached === i ? "now" : "todo";
            return (
              <li key={s.step} className={`step ${state}`} aria-current={state === "now" ? "step" : undefined}>
                <span className="dot" aria-hidden="true">{state === "done" ? "✓" : ""}</span>
                {s.label}
              </li>
            );
          })}
        </ol>
        {waitingForAirline && (
          <p className="note" role="status">
            The airline is taking longer than usual to issue your ticket. Your payment is only reserved, not charged, until
            they confirm. We're checking with them and will update this screen as soon as they do.
          </p>
        )}
        <p className="muted small">Please keep this screen open. Booking reference {booking.id}.</p>
      </main>
    </>
  );
}
