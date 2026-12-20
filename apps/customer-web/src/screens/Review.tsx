import { useEffect, useState } from "react";
import { api, FareGone, outboundSearch, returnSearch, SessionExpired, type Contact, type Customer, type Experience, type Quote, type Search, type Traveller } from "../api";
import { AIRLINE, CITY, dayLabel, duration, FARE_TYPE_LABEL, inr, time } from "../format";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  customer: Customer;
  search: Search;
  offerRef: string;
  /** Round trips: the chosen return fare (its search is {@link search} reversed, on the return date). */
  returnOfferRef?: string | undefined;
  onBack: () => void;
  onContinue: (quote: Quote, returnQuote: Quote | null, travellers: Traveller[], contact: Contact) => void;
  /** What the results page showed, so a re-priced fare is called out rather than silently changed. */
  seenPrice?: number | undefined;
  returnSeenPrice?: number | undefined;
  /** The bank's points line for the trip's total, if any. */
  pointsLine?: (price: number) => string | null;
  onSessionExpired: () => void;
  loadQuote?: typeof api.quote;
  /** Details already entered, when the customer comes back from the pay screen. */
  initialTravellers?: Traveller[] | undefined;
  initialContact?: Contact | undefined;
}

const NAME = /^[\p{L} .'-]{1,40}$/u;

/** Titles airlines accept, by traveller type. */
const TITLES: Record<Traveller["type"], string[]> = {
  ADULT: ["Mr", "Ms", "Mrs", "Dr", "Capt"],
  CHILD: ["Mstr", "Miss"],
  INFANT: ["Mstr", "Miss"],
};

/** Titles that don't say whether the traveller is male or female, so we ask. */
export const titleNeedsGender = (title: string) => title === "Dr" || title === "Capt";

/** Nationalities, Indian first. Airlines need it on Indian routes (MHA rule for foreign nationals). */
export const NATIONALITIES: Array<[string, string]> = [
  ["IN", "Indian"], ["AE", "Emirati"], ["AU", "Australian"], ["BD", "Bangladeshi"], ["CA", "Canadian"],
  ["CN", "Chinese"], ["FR", "French"], ["DE", "German"], ["IE", "Irish"], ["IT", "Italian"], ["JP", "Japanese"],
  ["MY", "Malaysian"], ["NP", "Nepali"], ["NL", "Dutch"], ["NZ", "New Zealander"], ["SA", "Saudi"],
  ["SG", "Singaporean"], ["ZA", "South African"], ["KR", "South Korean"], ["ES", "Spanish"], ["LK", "Sri Lankan"],
  ["TH", "Thai"], ["GB", "British"], ["US", "American"],
];

export function blankTravellers(search: Search, customer: Customer): Traveller[] {
  const list: Traveller[] = [];
  for (let i = 0; i < search.adults; i++) {
    list.push(i === 0
      ? { type: "ADULT", title: customer.profile.title ?? "", firstName: customer.firstName, lastName: customer.profile.lastName ?? "", nationality: "IN" }
      : { type: "ADULT", title: "", firstName: "", lastName: "", nationality: "IN" });
  }
  for (let i = 0; i < search.children; i++) list.push({ type: "CHILD", title: "", firstName: "", lastName: "", dateOfBirth: "", nationality: "IN" });
  for (let i = 0; i < search.infants; i++) list.push({ type: "INFANT", title: "", firstName: "", lastName: "", dateOfBirth: "", nationality: "IN" });
  return list;
}

export function travellerErrors(t: Traveller): string[] {
  const errors: string[] = [];
  if (!t.title) errors.push("Title");
  if (titleNeedsGender(t.title) && !t.gender) errors.push("Gender");
  if (!NAME.test(t.firstName.trim())) errors.push("First name as on ID");
  if (!NAME.test(t.lastName.trim())) errors.push("Last name as on ID");
  if (t.type !== "ADULT" && !t.dateOfBirth) errors.push("Date of birth");
  if (!t.nationality) errors.push("Nationality");
  return errors;
}

const contactValid = (c: Contact) => /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(c.email) && /^\+?[0-9 ]{8,16}$/.test(c.phone);

/** Price check and traveller details, prefilled from what the bank shared. */
export function Review({ experience, customer, search, offerRef, returnOfferRef, onBack, onContinue, onSessionExpired, pointsLine,
  seenPrice, returnSeenPrice, loadQuote = api.quote, initialTravellers, initialContact }: Props) {
  const [quotes, setQuotes] = useState<{ out: Quote; back: Quote | null } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [travellers, setTravellers] = useState<Traveller[]>(() => initialTravellers ?? blankTravellers(search, customer));
  const [contact, setContact] = useState<Contact>(
    () => initialContact ?? { email: customer.profile.email ?? "", phone: customer.profile.phone ?? "" });
  const [touched, setTouched] = useState(false);

  useEffect(() => {
    // Both legs are re-priced together, so the customer sees one checked total.
    Promise.all([
      loadQuote(offerRef, outboundSearch(search)),
      returnOfferRef ? loadQuote(returnOfferRef, returnSearch(search)) : Promise.resolve(null),
    ])
      .then(([out, back]) => setQuotes({ out, back }))
      .catch((e: unknown) => {
        if (e instanceof SessionExpired) onSessionExpired();
        else setError(e instanceof FareGone ? e.message : "Could not check the price. Please try again.");
      });
  }, [offerRef, returnOfferRef, search, loadQuote, onSessionExpired]);

  const update = (i: number, patch: Partial<Traveller>) =>
    setTravellers((list) => list.map((t, j) => (j === i ? { ...t, ...patch } : t)));

  const valid = travellers.every((t) => travellerErrors(t).length === 0) && contactValid(contact);
  const quote = quotes?.out;
  const total = quotes ? Number(quotes.out.price.amount) + (quotes.back ? Number(quotes.back.price.amount) : 0) : 0;
  const points = quotes ? pointsLine?.(total) : null;
  const seenTotal = seenPrice === undefined ? undefined : seenPrice + (quotes?.back ? returnSeenPrice ?? 0 : 0);
  const repriced = quotes && seenTotal !== undefined && seenTotal !== total;

  return (
    <>
      <Header experience={experience} onBack={onBack} title="Review your trip" />
      <main className="checkout">
        {error && (
          <div className="card empty" role="alert">
            <p>{error}</p>
            <button className="btn" onClick={onBack}>Back to flights</button>
          </div>
        )}
        {!quote && !error && <div className="skeleton" aria-busy="true" aria-label="Checking the latest price" />}
        {quotes && quote && (
          <>
            <TripCard quote={quotes.out} date={search.departureDate} label={quotes.back ? "Flight out" : "Your flight"} />
            {quotes.back && <TripCard quote={quotes.back} date={search.returnDate!} label="Flight back" />}
            {repriced && (
              <p className="note" role="status">
                The airline updated the price when we checked it: {inr(seenTotal!)} is now {inr(total)}. You’ll pay exactly what you see here.
              </p>
            )}

            {travellers.map((t, i) => (
              <section key={i} className="card" aria-label={`Traveller ${i + 1}`}>
                <p className="section-title">
                  Traveller {i + 1} <span className="muted small">{t.type === "ADULT" ? "Adult" : t.type === "CHILD" ? "Child" : "Infant"}</span>
                </p>
                {i === 0 && customer.profile.lastName && <p className="muted small">Filled in from your bank. Check it matches your ID.</p>}
                <div className="form-row">
                  <label className="input small-input">
                    <span>Title</span>
                    <select value={t.title} onChange={(e) => update(i, { title: e.target.value, ...(titleNeedsGender(e.target.value) ? {} : { gender: undefined }) })}>
                      {["", ...TITLES[t.type]].map((x) => <option key={x} value={x}>{x || "—"}</option>)}
                    </select>
                  </label>
                  <label className="input">
                    <span>First name</span>
                    <input value={t.firstName} autoComplete={i === 0 ? "given-name" : "off"} onChange={(e) => update(i, { firstName: e.target.value })} />
                  </label>
                </div>
                <label className="input">
                  <span>Last name</span>
                  <input value={t.lastName} autoComplete={i === 0 ? "family-name" : "off"} onChange={(e) => update(i, { lastName: e.target.value })} />
                </label>
                {titleNeedsGender(t.title) && (
                  <label className="input">
                    <span>Gender</span>
                    <select value={t.gender ?? ""} onChange={(e) => update(i, { gender: (e.target.value || undefined) as Traveller["gender"] })}>
                      <option value="">—</option>
                      <option value="MALE">Male</option>
                      <option value="FEMALE">Female</option>
                    </select>
                  </label>
                )}
                {t.type !== "ADULT" && (
                  <label className="input">
                    <span>Date of birth</span>
                    <input type="date" value={t.dateOfBirth ?? ""} onChange={(e) => update(i, { dateOfBirth: e.target.value })} />
                  </label>
                )}
                <label className="input">
                  <span>Nationality</span>
                  <select value={t.nationality ?? ""} onChange={(e) => update(i, { nationality: e.target.value })}>
                    {NATIONALITIES.map(([code, name]) => <option key={code} value={code}>{name}</option>)}
                  </select>
                </label>
                {touched && travellerErrors(t).length > 0 && <p className="note" role="alert">Please add: {travellerErrors(t).join(", ")}</p>}
              </section>
            ))}

            <section className="card" aria-label="Contact">
              <p className="section-title">Where we send the ticket</p>
              <label className="input">
                <span>Email</span>
                <input type="email" value={contact.email} autoComplete="email" onChange={(e) => setContact({ ...contact, email: e.target.value })} />
              </label>
              <label className="input">
                <span>Mobile</span>
                <input type="tel" value={contact.phone} autoComplete="tel" onChange={(e) => setContact({ ...contact, phone: e.target.value })} />
              </label>
              {touched && !contactValid(contact) && <p className="note" role="alert">Please check the email and mobile number.</p>}
            </section>

            <div className="pay-bar">
              <div>
                {!quotes.back && quote.strikePrice && <s className="muted small">{inr(quote.strikePrice.amount)}</s>}
                {quotes.back && <small className="muted">Round trip</small>}
                <strong>{inr(total)}</strong>
                {!quotes.back && quote.promotion && <small className="promo">{quote.promotion}</small>}
                {points && <small className="points-line">{points}</small>}
              </div>
              <button
                className="btn"
                onClick={() => {
                  setTouched(true);
                  if (valid) onContinue(quotes.out, quotes.back, travellers.map((t) => ({ ...t, firstName: t.firstName.trim(), lastName: t.lastName.trim() })), contact);
                }}
              >
                Continue to pay
              </button>
            </div>
          </>
        )}
      </main>
    </>
  );
}

/** One flight of the trip: times, airline, stops and what the fare includes. */
function TripCard({ quote, date, label }: { quote: Quote; date: string; label: string }) {
  const first = quote.segments[0];
  const last = quote.segments[quote.segments.length - 1];
  if (!first || !last) return null;
  return (
    <section className="card trip" aria-label={label}>
      <p className="eyebrow">{label} · {dayLabel(date)}</p>
      <p className="trip-route">
        <strong>{time(first.departure)}</strong> {CITY[first.origin] ?? first.origin}
        <span className="muted"> → </span>
        <strong>{time(last.arrival)}</strong> {CITY[last.destination] ?? last.destination}
      </p>
      <p className="muted small">
        {AIRLINE[first.carrierCode] ?? first.carrierCode} · {quote.segments.map((s) => `${s.carrierCode} ${s.flightNumber}`).join(", ")} ·{" "}
        {quote.segments.length === 1 ? "Non-stop" : `${quote.segments.length - 1} stop`} ·{" "}
        {duration(Math.round((Date.parse(last.arrival) - Date.parse(first.departure)) / 60000))}
      </p>
      <p className="small">
        {quote.fareFamily}{quote.fareType !== "PUBLISHED" ? ` · ${FARE_TYPE_LABEL[quote.fareType] ?? quote.fareType}` : ""} ·{" "}
        {quote.checkedBaggageKg > 0 ? `${quote.checkedBaggageKg} kg bag` : "Cabin bag only"} · {quote.refundable ? "Refundable" : "Non-refundable"} ·{" "}
        {inr(quote.price.amount)}
      </p>
    </section>
  );
}
