import type { WidgetProps } from "./context";

export function Trust({ experience }: WidgetProps) {
  const bank = experience.tenant.displayName;
  return (
    <section className="w-trust" aria-label="Why book here">
      <ul>
        <li>Booked inside your {bank} app, so you never re-enter your details</li>
        <li>Fares compared across several airlines and suppliers</li>
        <li>Prices shown are what you pay, with nothing added at checkout</li>
      </ul>
    </section>
  );
}
