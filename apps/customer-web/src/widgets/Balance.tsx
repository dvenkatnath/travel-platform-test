import type { WidgetProps } from "./context";
import { inr, number } from "../format";

export function Balance({ customer, experience, points }: WidgetProps) {
  const available = points?.available ?? customer.pointsBalance;
  return (
    <section className="w-balance" aria-label="Points balance">
      <p className="eyebrow">Your {experience.branding.pointsName}</p>
      <p className="bal-num">{number(available)}</p>
      <p className="bal-sub">
        {points ? `Worth ${inr(points.value)} on any flight. Mix points and pay.` : "Use them on any flight, or mix points and pay."}
      </p>
    </section>
  );
}
