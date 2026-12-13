import type { WidgetProps } from "./context";

export function Greet({ customer, tokens }: WidgetProps) {
  return (
    <section className="w-greet" aria-label="Greeting">
      <p className="eyebrow">Hello, {customer.firstName}</p>
      <h1 className="greet">{tokens.greet}</h1>
    </section>
  );
}
