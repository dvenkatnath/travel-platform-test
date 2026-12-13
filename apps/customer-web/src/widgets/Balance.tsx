import type { WidgetProps } from "./context";
import { number } from "../format";

export function Balance({ customer, experience }: WidgetProps) {
  return (
    <section className="w-balance" aria-label="Points balance">
      <p className="eyebrow">Your {experience.branding.pointsName}</p>
      <p className="bal-num">{number(customer.pointsBalance)}</p>
      <p className="bal-sub">Use them on any flight, or mix points and pay.</p>
    </section>
  );
}
