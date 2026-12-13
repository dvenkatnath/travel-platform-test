import { useCallback, useEffect, useState } from "react";
import { api, SessionExpired, type Customer, type Experience, type Fare, type Journey, type Search } from "./api";
import { addDays } from "./format";
import { FareSheet } from "./screens/FareSheet";
import { Gate } from "./screens/Gate";
import { Home } from "./screens/Home";
import { Results } from "./screens/Results";
import { ThemeRoot } from "./theme/ThemeRoot";

type Boot =
  | { kind: "loading" }
  | { kind: "signed-out"; expired: boolean }
  | { kind: "error"; message: string }
  | { kind: "ready"; customer: Customer; experience: Experience };

const today = () => new Date().toISOString().slice(0, 10);

export const defaultSearch = (): Search => ({
  origin: "DEL", destination: "BOM", departureDate: addDays(today(), 14), adults: 1, children: 0, infants: 0,
});

export function App() {
  const [boot, setBoot] = useState<Boot>({ kind: "loading" });
  const [screen, setScreen] = useState<"home" | "results">("home");
  const [search, setSearch] = useState<Search>(defaultSearch);
  const [journey, setJourney] = useState<Journey | null>(null);
  const [chosen, setChosen] = useState<Fare | null>(null);

  useEffect(() => {
    Promise.all([api.session(), api.experience()])
      .then(([customer, experience]) => setBoot({ kind: "ready", customer, experience }))
      .catch((e: unknown) =>
        setBoot(e instanceof SessionExpired ? { kind: "signed-out", expired: false } : { kind: "error", message: String((e as Error).message) }),
      );
  }, []);

  const expire = useCallback(() => setBoot({ kind: "signed-out", expired: true }), []);

  if (boot.kind === "loading") return <div className="boot" aria-busy="true" />;
  if (boot.kind === "signed-out") return <Gate expired={boot.expired} />;
  if (boot.kind === "error") return <main className="gate"><p role="alert">{boot.message}</p></main>;

  const { customer, experience } = boot;
  return (
    <ThemeRoot experience={experience}>
      {screen === "home" ? (
        <Home experience={experience} customer={customer} search={search} onSearchChange={setSearch} onSubmit={() => setScreen("results")} />
      ) : (
        <Results experience={experience} search={search} onSearchChange={setSearch} onBack={() => setScreen("home")}
          onPick={(j) => { setJourney(j); setChosen(null); }} onSessionExpired={expire} />
      )}
      {journey && <FareSheet journey={journey} onClose={() => setJourney(null)} onContinue={(f) => { setChosen(f); setJourney(null); }} />}
      {chosen && (
        <div className="toast" role="status">
          {chosen.fareFamily} fare held for review. Traveller details and points-plus-pay come in the next build.
          <button onClick={() => setChosen(null)} aria-label="Dismiss">×</button>
        </div>
      )}
    </ThemeRoot>
  );
}
