import type { WidgetProps } from "./context";

/** Bank offer banner. The live offer itself is applied by the SRP policy, so results show the real saving. */
export function Offer({ experience }: WidgetProps) {
  return (
    <section className="w-offer card" aria-label="Offer">
      <p className="eyebrow">{experience.tenant.displayName} offer</p>
      <p className="offer-title">Card offers are applied automatically</p>
      <p className="muted">Look for the tag on your results. No codes to remember.</p>
    </section>
  );
}
