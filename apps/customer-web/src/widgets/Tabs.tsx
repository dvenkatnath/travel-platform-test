import { useState } from "react";
import type { WidgetProps } from "./context";

const PRODUCTS = [
  { id: "flights", label: "Flights", live: true },
  { id: "hotels", label: "Hotels", live: false },
  { id: "trains", label: "Trains", live: false },
  { id: "buses", label: "Buses", live: false },
];

/** Product switcher. Only flights are live in the demo; the rest say so instead of pretending. */
export function Tabs(_: WidgetProps) {
  const [note, setNote] = useState<string | null>(null);
  return (
    <section className="w-tabs" aria-label="Products">
      <div className="tabs" role="tablist">
        {PRODUCTS.map((p) => (
          <button
            key={p.id}
            role="tab"
            aria-selected={p.live}
            className={p.live ? "tab on" : "tab"}
            onClick={() => setNote(p.live ? null : `${p.label} are coming soon.`)}
          >
            {p.label}
          </button>
        ))}
      </div>
      {note && <p className="note" role="status">{note}</p>}
    </section>
  );
}
