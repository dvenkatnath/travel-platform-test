import type { WidgetProps } from "./context";

export function Trips(_: WidgetProps) {
  return (
    <section className="w-trips card" aria-label="Your trips">
      <p className="section-title">Your trips</p>
      <p className="muted">No upcoming trips yet. Bookings you make here show up in this space.</p>
    </section>
  );
}
