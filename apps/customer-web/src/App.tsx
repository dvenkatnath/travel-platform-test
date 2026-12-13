import { useCallback, useEffect, useState } from "react";
import { api, SessionExpired, type Booking, type Contact, type Customer, type Experience, type Fare, type Journey, type Points, type Quote, type Search, type Traveller } from "./api";
import { addDays } from "./format";
import { Done } from "./screens/Done";
import { FareSheet } from "./screens/FareSheet";
import { Gate } from "./screens/Gate";
import { Home } from "./screens/Home";
import { Pay } from "./screens/Pay";
import { Processing } from "./screens/Processing";
import { Results } from "./screens/Results";
import { Review } from "./screens/Review";
import { ThemeRoot } from "./theme/ThemeRoot";

type Boot =
  | { kind: "loading" }
  | { kind: "signed-out"; expired: boolean }
  | { kind: "error"; message: string }
  | { kind: "ready"; customer: Customer; experience: Experience };

/** Where the customer is. Price, checkout and payment screens are fixed; only Home is composed from widgets. */
type Screen =
  | { name: "home" }
  | { name: "results" }
  | { name: "review"; fare: Fare }
  | { name: "pay"; quote: Quote; travellers: Traveller[]; contact: Contact }
  | { name: "processing"; booking: Booking }
  | { name: "done"; booking: Booking };

const today = () => new Date().toISOString().slice(0, 10);

export const defaultSearch = (): Search => ({
  origin: "DEL", destination: "BOM", departureDate: addDays(today(), 14), adults: 1, children: 0, infants: 0,
});

export function App() {
  const [boot, setBoot] = useState<Boot>({ kind: "loading" });
  const [screen, setScreen] = useState<Screen>({ name: "home" });
  const [search, setSearch] = useState<Search>(defaultSearch);
  const [journey, setJourney] = useState<Journey | null>(null);
  const [points, setPoints] = useState<Points | null>(null);
  const [trips, setTrips] = useState<Booking[] | null>(null);

  useEffect(() => {
    Promise.all([api.session(), api.experience()])
      .then(([customer, experience]) => setBoot({ kind: "ready", customer, experience }))
      .catch((e: unknown) =>
        setBoot(e instanceof SessionExpired ? { kind: "signed-out", expired: false } : { kind: "error", message: String((e as Error).message) }),
      );
  }, []);

  /** Balance and trips change after a booking, so they are reloaded whenever Home shows. */
  useEffect(() => {
    if (boot.kind !== "ready" || screen.name !== "home") return;
    api.points().then(setPoints).catch(() => setPoints(null));
    api.trips().then(setTrips).catch(() => setTrips(null));
  }, [boot.kind, screen.name]);

  const expire = useCallback(() => setBoot({ kind: "signed-out", expired: true }), []);
  const settle = useCallback((b: Booking) => setScreen(b.status === "PENDING" ? { name: "processing", booking: b } : { name: "done", booking: b }), []);

  if (boot.kind === "loading") return <div className="boot" aria-busy="true" />;
  if (boot.kind === "signed-out") return <Gate expired={boot.expired} />;
  if (boot.kind === "error") return <main className="gate"><p role="alert">{boot.message}</p></main>;

  const { customer, experience } = boot;
  const home = () => setScreen({ name: "home" });
  const results = () => setScreen({ name: "results" });

  return (
    <ThemeRoot experience={experience}>
      {screen.name === "home" && (
        <Home experience={experience} customer={customer} search={search} onSearchChange={setSearch} onSubmit={results}
          points={points} trips={trips} />
      )}
      {screen.name === "results" && (
        <Results experience={experience} search={search} onSearchChange={setSearch} onBack={home}
          onPick={setJourney} onSessionExpired={expire} />
      )}
      {screen.name === "review" && (
        <Review experience={experience} customer={customer} search={search} offerRef={screen.fare.offerRef} onBack={results}
          onSessionExpired={expire}
          onContinue={(quote, travellers, contact) => setScreen({ name: "pay", quote, travellers, contact })} />
      )}
      {screen.name === "pay" && (
        <Pay experience={experience} customer={customer} search={search} quote={screen.quote} travellers={screen.travellers}
          contact={screen.contact} onBack={results} onStarted={settle} onSessionExpired={expire} />
      )}
      {screen.name === "processing" && (
        <Processing experience={experience} booking={screen.booking} onUpdate={settle} onSessionExpired={expire} />
      )}
      {screen.name === "done" && <Done experience={experience} booking={screen.booking} onHome={home} onRetry={results} />}

      {journey && (
        <FareSheet journey={journey} onClose={() => setJourney(null)}
          onContinue={(fare) => { setJourney(null); setScreen({ name: "review", fare }); }} />
      )}
    </ThemeRoot>
  );
}
