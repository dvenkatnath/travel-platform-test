import { useEffect, useState, type FormEvent } from "react";
import { api, SignedOut, type Decision, type Match, type MarkupRule, type Money, type Policy, type Promotion, type SimSearch, type Simulation, type SimulationSide, type Strategy } from "../api";
import { NoticeBar, ReadOnly, Section, inr, type Notice } from "../components/ui";
import type { PageProps } from "./types";

export const STRATEGIES: Array<{ id: Strategy; name: string; description: string }> = [
  { id: "CUSTOMER_FIRST", name: "Lowest fare first", description: "Rank mostly on price and journey time. Margin plays no part in the order." },
  { id: "BALANCED", name: "Balanced", description: "Price and journey first, with some weight on margin, always inside the guardrails." },
  { id: "MARGIN_FIRST", name: "Best margin", description: "Give margin the most weight the guardrails allow. Cheapest sort still shows the cheapest." },
];

const AIRPORTS = ["DEL", "BOM", "BLR", "HYD", "MAA", "CCU", "GOI", "PNQ"];
const SEGMENTS = ["STANDARD", "INFINITE", "PRIVATE"];

const plusDays = (days: number) => new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10);

export const matchLabel = (m: Match | null | undefined) => {
  if (!m) return "All flights";
  const parts: string[] = [];
  if (m.origin || m.destination) parts.push(`${m.origin ?? "any"} to ${m.destination ?? "any"}`);
  if (m.carrier) parts.push(`airline ${m.carrier}`);
  if (m.fareType) parts.push(`${m.fareType.toLowerCase().replace(/_/g, " ")} fares`);
  if (m.segment) parts.push(`segment ${m.segment}`);
  return parts.length ? parts.join(", ") : "All flights";
};

const markupLabel = (r: MarkupRule) => `${Number(r.percent)}% + ${inr(r.fixedInr)}`;

const promoLabel = (p: Promotion) => {
  const pct = Number(p.percentOff ?? 0);
  const fixed = Number(p.fixedOffInr ?? 0);
  const off = [pct ? `${pct}% off` : null, fixed ? `${inr(fixed)} off` : null].filter(Boolean).join(" + ") || "No discount";
  return p.maxOffInr ? `${off}, up to ${inr(p.maxOffInr)}` : off;
};

const dates = (p: Promotion) =>
  p.validFrom || p.validTo ? `${p.validFrom ?? "now"} to ${p.validTo ?? "open"}` : "Always";

const amount = (m: Money | number | string | null | undefined) =>
  m === null || m === undefined ? null : typeof m === "object" ? Number(m.amount) : Number(m);

/** Journey keys look like "M94820@DEL2026-12-27"; staff only need the flight. */
const flight = (journeyKey: string) => journeyKey.split("@")[0] ?? journeyKey;

const blank = (s: string) => (s.trim() ? s.trim().toUpperCase() : null);

function NumberField({ label, value, onChange, disabled, step = "0.5", suffix }: {
  label: string; value: number; onChange: (n: number) => void; disabled: boolean; step?: string; suffix?: string;
}) {
  return (
    <label className="field field-num">{label}
      <span className="num-wrap">
        <input type="number" min="0" step={step} value={Number(value)} disabled={disabled}
          onChange={(e) => onChange(e.target.value === "" ? 0 : Number(e.target.value))} />
        {suffix && <span className="muted small">{suffix}</span>}
      </span>
    </label>
  );
}

function AddMarkupRule({ onAdd, disabled }: { onAdd: (r: MarkupRule) => void; disabled: boolean }) {
  const [f, setF] = useState({ name: "", origin: "", destination: "", carrier: "", segment: "", percent: "2", fixed: "0" });
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!f.name.trim()) return;
    onAdd({
      name: f.name.trim(), percent: Number(f.percent) || 0, fixedInr: Number(f.fixed) || 0,
      match: { origin: blank(f.origin), destination: blank(f.destination), carrier: blank(f.carrier), segment: blank(f.segment) },
    });
    setF({ ...f, name: "", origin: "", destination: "", carrier: "", segment: "" });
  };
  const input = (key: keyof typeof f, label: string, size = 6) => (
    <label className="field field-inline">{label}
      <input size={size} value={f[key]} disabled={disabled} onChange={(e) => setF({ ...f, [key]: e.target.value })} />
    </label>
  );
  return (
    <form className="add-row" onSubmit={submit} aria-label="Add markup rule">
      {input("name", "Rule name", 18)}
      {input("origin", "From")}
      {input("destination", "To")}
      {input("carrier", "Airline")}
      {input("segment", "Segment", 9)}
      {input("percent", "Markup %", 4)}
      {input("fixed", "Plus ₹", 4)}
      <button type="submit" className="btn btn-secondary btn-small" disabled={disabled || !f.name.trim()}>Add rule</button>
    </form>
  );
}

function AddPromotion({ onAdd, disabled }: { onAdd: (p: Promotion) => void; disabled: boolean }) {
  const [f, setF] = useState({ label: "", percentOff: "", fixedOffInr: "", maxOffInr: "", fundedBy: "BANK", origin: "", destination: "", segment: "", validTo: "" });
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!f.label.trim()) return;
    const id = `${f.label.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "").slice(0, 30)}-${Date.now().toString(36).slice(-4)}`;
    onAdd({
      id, label: f.label.trim(), fundedBy: f.fundedBy as Promotion["fundedBy"],
      percentOff: f.percentOff ? Number(f.percentOff) : null, fixedOffInr: f.fixedOffInr ? Number(f.fixedOffInr) : null,
      maxOffInr: f.maxOffInr ? Number(f.maxOffInr) : null, validTo: f.validTo || null,
      match: { origin: blank(f.origin), destination: blank(f.destination), segment: blank(f.segment) },
    });
    setF({ ...f, label: "", percentOff: "", fixedOffInr: "", maxOffInr: "" });
  };
  const input = (key: keyof typeof f, label: string, size = 6, type = "text") => (
    <label className="field field-inline">{label}
      <input size={size} type={type} value={f[key]} disabled={disabled} onChange={(e) => setF({ ...f, [key]: e.target.value })} />
    </label>
  );
  return (
    <form className="add-row" onSubmit={submit} aria-label="Add promotion">
      {input("label", "Label customers see", 22)}
      {input("percentOff", "% off", 4)}
      {input("fixedOffInr", "₹ off", 5)}
      {input("maxOffInr", "Up to ₹", 5)}
      <label className="field field-inline">Paid by
        <select value={f.fundedBy} disabled={disabled} onChange={(e) => setF({ ...f, fundedBy: e.target.value })}>
          <option value="BANK">Bank</option>
          <option value="PLATFORM">Platform</option>
        </select>
      </label>
      {input("origin", "From")}
      {input("destination", "To")}
      {input("segment", "Segment", 9)}
      {input("validTo", "Ends", 10, "date")}
      <button type="submit" className="btn btn-secondary btn-small" disabled={disabled || !f.label.trim()}>Add promotion</button>
    </form>
  );
}

function SideSummary({ title, side }: { title: string; side: SimulationSide }) {
  const top = side.topFive.find((d) => d.journeyKey === side.topPick?.journeyKey) ?? side.topFive[0];
  return (
    <div className="sim-side">
      <h3>{title}</h3>
      <dl className="kv">
        <dt>Cheapest shown</dt><dd>{inr(side.summary?.cheapestPrice?.amount)}</dd>
        <dt>Recommended price</dt><dd>{inr(side.summary?.recommendedPrice?.amount)}</dd>
        <dt>Top pick</dt><dd>{top ? `${flight(top.journeyKey)} · ${top.fareFamily} · ${top.supplierId}` : "–"}</dd>
        <dt>Promotions applied</dt><dd>{side.stats.promotionsApplied}</dd>
        <dt>Margin on shown fares</dt><dd>{inr(amount(side.stats.totalMarginOfShownFromFares))}</dd>
      </dl>
      {side.topPick && side.topPick.reasons.length > 0 && <p className="muted small">Why: {side.topPick.reasons.join("; ")}</p>}
    </div>
  );
}

function DecisionTable({ rows }: { rows: Decision[] }) {
  return (
    <table className="table table-compact">
      <thead>
        <tr><th scope="col">Flight</th><th scope="col">Supplier</th><th scope="col">Net</th><th scope="col">Markup rule</th><th scope="col">Discount</th><th scope="col">Customer pays</th><th scope="col">Margin</th></tr>
      </thead>
      <tbody>
        {rows.map((d, i) => (
          <tr key={`${d.journeyKey}-${i}`}>
            <th scope="row">{flight(d.journeyKey)} <span className="muted small">{d.fareFamily}</span></th>
            <td>{d.supplierId}</td>
            <td>{inr(d.net.amount)}</td>
            <td>{d.markupRule} ({inr(d.markup.amount)})</td>
            <td>{d.discount && Number(d.discount.amount) > 0 ? `${inr(d.discount.amount)}${d.promotion ? ` · ${d.promotion}` : ""}` : "–"}</td>
            <td><strong>{inr(d.sell.amount)}</strong></td>
            <td>{inr(d.margin.amount)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

export function RulesPage({ me, onSignedOut }: PageProps) {
  const canEdit = me.roles.includes("rules");
  const [live, setLive] = useState<Policy | null>(null);
  const [draft, setDraft] = useState<Policy | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<Notice>(null);
  const [search, setSearch] = useState<SimSearch>({ origin: "DEL", destination: "BOM", departureDate: plusDays(14), adults: 1 });
  const [segment, setSegment] = useState("STANDARD");
  const [sim, setSim] = useState<Simulation | null>(null);
  const [simError, setSimError] = useState<string | null>(null);

  const fail = (e: unknown, to: (s: string) => void) => { if (e instanceof SignedOut) onSignedOut(); else to((e as Error).message); };
  const load = () => api.policy().then((p) => { setLive(p); setDraft(p); }).catch((e) => fail(e, (text) => setNotice({ kind: "error", text })));
  useEffect(() => { void load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  if (!live || !draft) {
    return <main className="page"><h1>Search rules</h1><NoticeBar notice={notice} />{!notice && <div className="boot" aria-busy="true" />}</main>;
  }

  const set = (patch: Partial<Policy>) => { setDraft({ ...draft, ...patch }); setNotice(null); setSim(null); };
  const dirty = JSON.stringify(draft) !== JSON.stringify(live);
  const g = draft.guardrails;

  const moveRule = (i: number, d: number) => {
    const j = i + d;
    if (j < 0 || j >= draft.markupRules.length) return;
    const rules = [...draft.markupRules];
    [rules[i], rules[j]] = [rules[j]!, rules[i]!];
    set({ markupRules: rules });
  };

  const publish = async () => {
    setBusy(true);
    try {
      await api.savePolicy(draft);
      await load();
      setNotice({ kind: "ok", text: "Rules published. New searches use them straight away." });
    } catch (e) {
      fail(e, (text) => setNotice({ kind: "error", text }));
    } finally {
      setBusy(false);
    }
  };

  const simulate = async () => {
    setBusy(true);
    setSimError(null);
    try {
      setSim(await api.simulate(draft, search, segment === "STANDARD" ? null : segment));
    } catch (e) {
      fail(e, setSimError);
    } finally {
      setBusy(false);
    }
  };

  const marginDelta = sim ? amount(sim.marginChange) ?? 0 : 0;

  return (
    <main className="page">
      <div className="page-head">
        <div>
          <h1>Search rules</h1>
          <p className="muted">Decide which fares customers see, from which supplier, at what price and in what order.</p>
        </div>
        <div className="actions">
          <button type="button" className="btn btn-secondary" disabled={!dirty || busy} onClick={() => { setDraft(live); setSim(null); }}>Discard changes</button>
          <button type="button" className="btn btn-primary" disabled={!canEdit || !dirty || busy} onClick={publish}>Publish rules</button>
        </div>
      </div>
      {!canEdit && <ReadOnly role="search rules" />}
      <NoticeBar notice={notice} />

      <Section title="Default strategy for flights">
        <div className="theme-grid">
          {STRATEGIES.map((s) => (
            <button key={s.id} type="button" className="strategy" aria-pressed={draft.strategy === s.id} disabled={!canEdit} onClick={() => set({ strategy: s.id })}>
              <strong>{s.name}</strong>
              <span className="muted small">{s.description}</span>
            </button>
          ))}
        </div>
        <div className="form-row">
          <NumberField label="Standard markup" suffix="% of net fare" value={draft.defaultMarkup.percent} disabled={!canEdit}
            onChange={(n) => set({ defaultMarkup: { ...draft.defaultMarkup, percent: n } })} />
          <NumberField label="Plus per booking" suffix="₹" step="1" value={draft.defaultMarkup.fixedInr} disabled={!canEdit}
            onChange={(n) => set({ defaultMarkup: { ...draft.defaultMarkup, fixedInr: n } })} />
        </div>
      </Section>

      <Section title="Guardrails (always on)">
        <div className="form-row">
          <NumberField label="Maximum markup" suffix="% of net fare" value={g.maxMarkupPercent} disabled={!canEdit}
            onChange={(n) => set({ guardrails: { ...g, maxMarkupPercent: n } })} />
          <NumberField label="Top pick at most" suffix="% above cheapest" value={g.maxTopPickPremiumPercent} disabled={!canEdit}
            onChange={(n) => set({ guardrails: { ...g, maxTopPickPremiumPercent: n } })} />
          <NumberField label="Platform-paid offers stop at margin" suffix="₹ per booking" step="10" value={g.minMarginInr} disabled={!canEdit}
            onChange={(n) => set({ guardrails: { ...g, minMarginInr: n } })} />
        </div>
        <ul className="plain small">
          <li>The Cheapest sort always shows the cheapest fare we can sell.</li>
          <li>Promoted and discounted fares are always labelled.</li>
          <li>Every result can be explained: support sees which rule priced it.</li>
        </ul>
      </Section>

      <Section title="Markup rules, in priority order" aside={<span className="muted small">The first matching rule wins; otherwise the standard markup applies.</span>}>
        <table className="table">
          <thead><tr><th scope="col">#</th><th scope="col">Rule</th><th scope="col">Applies to</th><th scope="col">Markup</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
          <tbody>
            {draft.markupRules.length === 0 && <tr><td colSpan={5} className="muted">No special rules. Every fare gets the standard markup.</td></tr>}
            {draft.markupRules.map((r, i) => (
              <tr key={`${r.name}-${i}`}>
                <td>{i + 1}</td>
                <th scope="row">{r.name}</th>
                <td>{matchLabel(r.match)}</td>
                <td>{markupLabel(r)}</td>
                <td className="actions">
                  <button type="button" className="icon-btn" aria-label={`Move ${r.name} up`} disabled={!canEdit || i === 0} onClick={() => moveRule(i, -1)}>↑</button>
                  <button type="button" className="icon-btn" aria-label={`Move ${r.name} down`} disabled={!canEdit || i === draft.markupRules.length - 1} onClick={() => moveRule(i, 1)}>↓</button>
                  <button type="button" className="btn btn-small btn-secondary" disabled={!canEdit}
                    onClick={() => set({ markupRules: draft.markupRules.filter((_, k) => k !== i) })}>Remove</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {canEdit && <AddMarkupRule disabled={!canEdit} onAdd={(r) => set({ markupRules: [...draft.markupRules, r] })} />}
      </Section>

      <Section title="Promotions" aside={<span className="muted small">The biggest live discount wins; offers do not stack.</span>}>
        <table className="table">
          <thead><tr><th scope="col">Label</th><th scope="col">Applies to</th><th scope="col">Discount</th><th scope="col">Paid by</th><th scope="col">Dates</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
          <tbody>
            {draft.promotions.length === 0 && <tr><td colSpan={6} className="muted">No promotions.</td></tr>}
            {draft.promotions.map((p) => (
              <tr key={p.id}>
                <th scope="row">{p.label}</th>
                <td>{matchLabel(p.match)}</td>
                <td>{promoLabel(p)}</td>
                <td>{p.fundedBy === "BANK" ? "Bank" : "Platform"}</td>
                <td className="small">{dates(p)}</td>
                <td className="actions">
                  <button type="button" className="btn btn-small btn-secondary" disabled={!canEdit}
                    onClick={() => set({ promotions: draft.promotions.filter((x) => x.id !== p.id) })}>Remove</button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        {canEdit && <AddPromotion disabled={!canEdit} onAdd={(p) => set({ promotions: [...draft.promotions, p] })} />}
      </Section>

      <Section title="Simulate before publishing">
        {!canEdit ? <p className="muted">Simulation shows margins, so it needs the search rules role.</p> : (
          <>
            <p className="muted small">Runs a live search with the published rules and with your draft, side by side. Nothing changes for customers.</p>
            <div className="form-row">
              <label className="field field-inline">From
                <select value={search.origin} onChange={(e) => setSearch({ ...search, origin: e.target.value })}>
                  {AIRPORTS.map((a) => <option key={a}>{a}</option>)}
                </select>
              </label>
              <label className="field field-inline">To
                <select value={search.destination} onChange={(e) => setSearch({ ...search, destination: e.target.value })}>
                  {AIRPORTS.map((a) => <option key={a}>{a}</option>)}
                </select>
              </label>
              <label className="field field-inline">Date
                <input type="date" value={search.departureDate} onChange={(e) => setSearch({ ...search, departureDate: e.target.value })} />
              </label>
              <label className="field field-inline">Customer segment
                <select value={segment} onChange={(e) => setSegment(e.target.value)}>
                  {SEGMENTS.map((s) => <option key={s}>{s}</option>)}
                </select>
              </label>
              <button type="button" className="btn btn-primary" disabled={busy || search.origin === search.destination} onClick={simulate}>
                {busy ? "Running…" : "Run simulation"}
              </button>
            </div>
            {simError && <p className="notice notice-error" role="alert">{simError}</p>}
            {sim && (
              <div className="sim" aria-label="Simulation result">
                <div className="stat-row">
                  <div className="stat"><span className="stat-num">{marginDelta >= 0 ? "+" : "−"}{inr(Math.abs(marginDelta))}</span><span className="muted small">margin change across shown fares</span></div>
                  <div className="stat"><span className="stat-num">{sim.topPickChanged ? "Yes" : "No"}</span><span className="muted small">new top pick</span></div>
                  <div className="stat"><span className="stat-num">{sim.draft.stats.offersIn}</span><span className="muted small">offers from suppliers</span></div>
                </div>
                <div className="sim-grid">
                  <SideSummary title="Published rules" side={sim.current} />
                  <SideSummary title="Your draft" side={sim.draft} />
                </div>
                <h3>How the draft prices the top five</h3>
                <DecisionTable rows={sim.draft.topFive} />
              </div>
            )}
          </>
        )}
      </Section>
    </main>
  );
}
