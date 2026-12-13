import { useEffect, useState } from "react";
import { api } from "../api";

const BANKS: Record<string, { name: string; color: string }> = {
  aurora: { name: "Aurora Bank", color: "#1E3A8A" },
  meridian: { name: "Meridian Bank", color: "#0F6B53" },
  saffron: { name: "Saffron Finance", color: "#B4441C" },
};

/**
 * Shown when there is no session. In a bank's app the customer never sees this: the app hands
 * them off with a signed token. For demos it stands in for the bank apps (fictional banks only).
 */
export function Gate({ expired }: { expired?: boolean }) {
  const [personas, setPersonas] = useState<Record<string, Array<{ id: string; label: string }>> | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    api.personas().then(setPersonas).catch(() => setFailed(true));
  }, []);

  return (
    <main className="gate">
      <h1>Open travel from a bank app</h1>
      {expired && <p className="note" role="status">Your session ended. Open travel again from your bank.</p>}
      {failed && <p className="muted">Open travel from your bank’s app to continue.</p>}
      {personas &&
        Object.entries(personas).map(([bank, list]) => (
          <section key={bank} className="gate-bank" style={{ borderColor: BANKS[bank]?.color }}>
            <h2 style={{ color: BANKS[bank]?.color }}>{BANKS[bank]?.name ?? bank}</h2>
            <ul>
              {list.map((p) => (
                <li key={p.id}>
                  <a href={`/sso/mock/login?bank=${bank}&persona=${p.id}`}>{p.label}</a>
                </li>
              ))}
            </ul>
          </section>
        ))}
      {personas && <p className="muted small">Demo sign-in. Banks and customers are fictional.</p>}
    </main>
  );
}
