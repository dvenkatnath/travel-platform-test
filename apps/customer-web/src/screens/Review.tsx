import { useEffect, useState } from "react";
import { api, FareGone, SessionExpired, type Contact, type Customer, type Experience, type Quote, type Search, type Traveller } from "../api";
import { AIRLINE, CITY, dayLabel, duration, FARE_TYPE_LABEL, inr, time } from "../format";
import { Header } from "./Header";

interface Props {
  experience: Experience;
  customer: Customer;
  search: Search;
  offerRef: string;
  onBack: () => void;
  onContinue: (quote: Quote, travellers: Traveller[], contact: Contact) => void;
  onSessionExpired: () => void;
  loadQuote?: typeof api.quote;
}

const NAME = /^[\p{L} .'-]{1,40}$/u;

export function blankTravellers(search: Search, customer: Customer): Traveller[] {
  const list: Traveller[] = [];
  for (let i = 0; i < search.adults; i++) {
    list.push(i === 0
      ? { type: "ADULT", title: customer.profile.title ?? "", firstName: customer.firstName, lastName: customer.profile.lastName ?? "" }
      : { type: "ADULT", title: "", firstName: "", lastName: "" });
  }
  for (let i = 0; i < search.children; i++) list.push({ type: "CHILD", title: "", firstName: "", lastName: "", dateOfBirth: "" });
  for (let i = 0; i < search.infants; i++) list.push({ type: "INFANT", title: "", firstName: "", lastName: "", dateOfBirth: "" });
  return list;
}

export function travellerErrors(t: Traveller): string[] {
  const errors: string[] = [];
  if (!NAME.test(t.firstName.trim())) errors.push("First name as on ID");
  if (!NAME.test(t.lastName.trim())) errors.push("Last name as on ID");
  if (t.type !== "ADULT" && !t.dateOfBirth) errors.push("Date of birth");
  return errors;
}

const contactValid = (c: Contact) => /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(c.email) && /^\+?[0-9 ]{8,16}$/.test(c.phone);

/** Price check and traveller details, prefilled from what the bank shared. */
export function Review({ experience, customer, search, offerRef, onBack, onContinue, onSessionExpired, loadQuote = api.quote }: Props) {
  const [quote, setQuote] = useState<Quote | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [travellers, setTravellers] = useState<Traveller[]>(() => blankTravellers(search, customer));
  const [contact, setContact] = useState<Contact>({ email: customer.profile.email ?? "", phone: customer.profile.phone ?? "" });
  const [touched, setTouched] = useState(false);

  useEffect(() => {
    loadQuote(offerRef, search)
      .then(setQuote)
      .catch((e: unknown) => {
        if (e instanceof SessionExpired) onSessionExpired();
        else setError(e instanceof FareGone ? e.message : "Could not check the price. Please try again.");
      });
  }, [offerRef, search, loadQuote, onSessionExpired]);

  const update = (i: number, patch: Partial<Traveller>) =>
    setTravellers((list) => list.map((t, j) => (j === i ? { ...t, ...patch } : t)));

  const valid = travellers.every((t) => travellerErrors(t).length === 0) && contactValid(contact);
  const first = quote?.segments[0];
  const last = quote?.segments[quote.segments.length - 1];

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
        {quote && first && last && (
          <>
            <section className="card trip" aria-label="Your flight">
              <p className="eyebrow">{dayLabel(search.departureDate)}</p>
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
                {quote.checkedBaggageKg > 0 ? `${quote.checkedBaggageKg} kg bag` : "Cabin bag only"} · {quote.refundable ? "Refundable" : "Non-refundable"}
              </p>
            </section>

            {travellers.map((t, i) => (
              <section key={i} className="card" aria-label={`Traveller ${i + 1}`}>
                <p className="section-title">
                  Traveller {i + 1} <span className="muted small">{t.type === "ADULT" ? "Adult" : t.type === "CHILD" ? "Child" : "Infant"}</span>
                </p>
                {i === 0 && customer.profile.lastName && <p className="muted small">Filled in from your bank. Check it matches your ID.</p>}
                <div className="form-row">
                  <label className="input small-input">
                    <span>Title</span>
                    <select value={t.title} onChange={(e) => update(i, { title: e.target.value })}>
                      {["", "Mr", "Ms", "Mrs", "Dr", "Capt", "Mstr", "Miss"].map((x) => <option key={x} value={x}>{x || "—"}</option>)}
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
                {t.type !== "ADULT" && (
                  <label className="input">
                    <span>Date of birth</span>
                    <input type="date" value={t.dateOfBirth ?? ""} onChange={(e) => update(i, { dateOfBirth: e.target.value })} />
                  </label>
                )}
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
                {quote.strikePrice && <s className="muted small">{inr(quote.strikePrice.amount)}</s>}
                <strong>{inr(quote.price.amount)}</strong>
                {quote.promotion && <small className="promo">{quote.promotion}</small>}
              </div>
              <button
                className="btn"
                onClick={() => {
                  setTouched(true);
                  if (valid) onContinue(quote, travellers.map((t) => ({ ...t, firstName: t.firstName.trim(), lastName: t.lastName.trim() })), contact);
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
