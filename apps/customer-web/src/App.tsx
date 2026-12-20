import { useCallback, useEffect, useState } from "react";
import { api, isRoundTrip, outboundSearch, returnSearch, SessionExpired, type Booking, type Contact, type Customer, type Experience, type Fare, type HotelSearch, type Journey, type Points, type Quote, type Search, type Traveller } from "./api";
import { addDays, AIRLINE, inr, time } from "./format";
import { pointsLine } from "./points";
import { Done } from "./screens/Done";
import { FareSheet } from "./screens/FareSheet";
import { Gate } from "./screens/Gate";
import { Home } from "./screens/Home";
import { Hotels } from "./screens/Hotels";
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
  | { name: "results"; leg: "out" | "back" }
  | { name: "review"; fare: Fare; returnFare?: Fare | undefined; travellers?: Traveller[]; contact?: Contact }
  | { name: "pay"; fare: Fare; returnFare?: Fare | undefined; quote: Quote; returnQuote: Quote | null; travellers: Traveller[]; contact: Contact }
  | { name: "processing"; booking: Booking }
  | { name: "done"; booking: Booking }
  | { name: "hotels"; search: HotelSearch; booking: Booking };

/** The flight out of a round trip, chosen before the flight back. */
interface ChosenOut { fare: Fare; label: string }

const today = () => new Date().toISOString().slice(0, 10);

export const defaultSearch = (): Search => ({
  origin: "DEL", destination: "BOM", departureDate: addDays(today(), 14), adults: 1, children: 0, infants: 0,
});

export function App() {
  const [boot, setBoot] = useState<Boot>({ kind: "loading" });
  const [screen, setScreen] = useState<Screen>({ name: "home" });
  const [search, setSearch] = useState<Search>(defaultSearch);
  const [journey, setJourney] = useState<Journey | null>(null);
  const [chosenOut, setChosenOut] = useState<ChosenOut | null>(null);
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
  const results = () => { setChosenOut(null); setScreen({ name: "results", leg: "out" }); };
  const round = isRoundTrip(search);
  const pointsName = experience.branding.pointsName;
  const linePoints = (price: number) => pointsLine(experience.branding.pointsDisplay, points, price, pointsName);
  const leg = screen.name === "results" ? screen.leg : "out";

  /** Changing the date on the results page changes the date of the flight being chosen. */
  const changeLegSearch = (s: Search) => {
    if (leg === "back") return setSearch({ ...search, returnDate: s.departureDate });
    const returnDate = search.returnDate && search.returnDate < s.departureDate ? s.departureDate : search.returnDate;
    setSearch({ ...s, ...(round ? { returnDate } : {}) });
  };

  const fareChosen = (fare: Fare, j: Journey) => {
    setJourney(null);
    if (round && leg === "out") {
      const first = j.segments[0]!;
      setChosenOut({ fare, label: `Out: ${time(first.departure)} ${AIRLINE[first.carrierCode] ?? first.carrierCode} · ${inr(fare.price.amount)}` });
      setScreen({ name: "results", leg: "back" });
    } else if (round && chosenOut) {
      setScreen({ name: "review", fare: chosenOut.fare, returnFare: fare });
    } else {
      setScreen({ name: "review", fare });
    }
  };

  return (
    <ThemeRoot experience={experience}>
      {screen.name === "home" && (
        <Home experience={experience} customer={customer} search={search} onSearchChange={setSearch} onSubmit={results}
          points={points} trips={trips} />
      )}
      {screen.name === "results" && (
        <Results key={screen.leg} experience={experience} search={screen.leg === "back" ? returnSearch(search) : outboundSearch(search)}
          onSearchChange={changeLegSearch} onPick={setJourney} onSessionExpired={expire} pointsLine={linePoints}
          onBack={screen.leg === "back" ? () => setScreen({ name: "results", leg: "out" }) : home}
          leg={round ? { step: screen.leg, chosenOut: chosenOut?.label } : undefined} />
      )}
      {screen.name === "review" && (
        <Review experience={experience} customer={customer} search={search} offerRef={screen.fare.offerRef}
          returnOfferRef={screen.returnFare?.offerRef} seenPrice={Number(screen.fare.price.amount)}
          returnSeenPrice={screen.returnFare ? Number(screen.returnFare.price.amount) : undefined} onBack={results} onSessionExpired={expire} pointsLine={linePoints}
          initialTravellers={screen.travellers} initialContact={screen.contact}
          onContinue={(quote, returnQuote, travellers, contact) =>
            setScreen({ name: "pay", fare: screen.fare, returnFare: screen.returnFare, quote, returnQuote, travellers, contact })} />
      )}
      {screen.name === "pay" && (
        <Pay experience={experience} customer={customer} search={search} quote={screen.quote} returnQuote={screen.returnQuote}
          travellers={screen.travellers}
          contact={screen.contact} onStarted={settle} onSessionExpired={expire}
          onBack={() => setScreen({ name: "review", fare: screen.fare, returnFare: screen.returnFare, travellers: screen.travellers, contact: screen.contact })} />
      )}
      {screen.name === "processing" && (
        <Processing experience={experience} booking={screen.booking} onUpdate={settle} onSessionExpired={expire} />
      )}
      {screen.name === "done" && (
        <Done experience={experience} booking={screen.booking} onHome={home} onRetry={results} points={points}
          onHotels={(stay) => setScreen({ name: "hotels", search: stay, booking: screen.booking })} />
      )}
      {screen.name === "hotels" && (
        <Hotels experience={experience} initial={screen.search} onSessionExpired={expire} pointsLine={linePoints}
          onBack={() => setScreen({ name: "done", booking: screen.booking })} />
      )}

      {journey && (
        <FareSheet journey={journey} onClose={() => setJourney(null)} pointsLine={linePoints}
          continueLabel={round && leg === "out" ? "Continue to flight back" : "Continue"}
          onContinue={(fare) => fareChosen(fare, journey)} />
      )}
    </ThemeRoot>
  );
}
