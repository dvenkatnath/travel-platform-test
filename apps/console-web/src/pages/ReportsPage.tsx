import { useEffect, useState } from "react";
import { api, SignedOut, type ReportProduct, type SupplierReport, type SupplierScore } from "../api";
import { NoticeBar, Section, inr, type Notice } from "../components/ui";
import type { PageProps } from "./types";

/** Money in the way Indian finance teams read it: crore and lakh. */
export const money = (n: number) =>
  n >= 1e7 ? `₹${(n / 1e7).toFixed(2)} Cr` : n >= 1e5 ? `₹${(n / 1e5).toFixed(1)} L` : inr(n);
const count = (n: number) => new Intl.NumberFormat("en-IN").format(n);
const pct = (n: number, dp = 1) => `${n.toFixed(dp)}%`;
const shortDate = (iso: string) => new Date(`${iso}T00:00:00Z`).toLocaleDateString("en-IN", { day: "numeric", month: "short", timeZone: "UTC" });

const PERIODS = [7, 30, 90] as const;
const PRODUCTS: Array<{ id: ReportProduct; label: string }> = [
  { id: "ALL", label: "Flights and hotels" },
  { id: "FLIGHTS", label: "Flights" },
  { id: "HOTELS", label: "Hotels" },
];
const METRICS = [
  { id: "value", label: "Booking value", format: money },
  { id: "bookings", label: "Bookings", format: count },
  { id: "margin", label: "Margin", format: money },
] as const;
type MetricId = (typeof METRICS)[number]["id"];

const HEALTH: Record<string, { label: string; tone: string }> = {
  CLOSED: { label: "Healthy", tone: "pill-green" },
  HALF_OPEN: { label: "Recovering", tone: "pill-amber" },
  OPEN: { label: "Paused", tone: "pill-red" },
};

/** Uptime against the 99.9% target in supplier contracts. */
const uptimeStatus = (u: number) =>
  u >= 99.9 ? { label: "Meets target", tone: "pill-green" } : u >= 99.5 ? { label: "Below target", tone: "pill-amber" } : { label: "Breach", tone: "pill-red" };

interface Props extends PageProps { scope?: "bank" | "platform" }

export function ReportsPage({ me, onSignedOut, scope = "bank" }: Props) {
  const canView = scope === "platform" || me.roles.includes("reports");
  const [days, setDays] = useState<number>(30);
  const [product, setProduct] = useState<ReportProduct>("ALL");
  const [report, setReport] = useState<SupplierReport | null>(null);
  const [notice, setNotice] = useState<Notice>(null);

  useEffect(() => {
    if (!canView) return;
    let live = true;
    setNotice(null);
    api.supplierReport(days, product, scope)
      .then((r) => { if (live) setReport(r); })
      .catch((e: unknown) => { if (e instanceof SignedOut) onSignedOut(); else if (live) setNotice({ kind: "error", text: (e as Error).message }); });
    return () => { live = false; };
  }, [days, product, scope, canView, onSignedOut]);

  const who = scope === "platform" ? "all banks" : me.tenantName;

  if (!canView) {
    return (
      <main className="page">
        <h1>Supplier reports</h1>
        <p className="notice notice-info" role="note">Reports show margins, so they need the Reports right. Ask your bank's console admin.</p>
      </main>
    );
  }

  return (
    <main className="page reports">
      <div className="page-head">
        <div>
          <h1>Supplier reports</h1>
          <p className="muted">How each supplier performs for {who}: volume, value, margin and reliability.</p>
        </div>
        {report && <button type="button" className="btn btn-secondary btn-small" onClick={() => downloadCsv(report, who)}>Download CSV</button>}
      </div>

      <div className="filters" role="group" aria-label="Report filters">
        <Segmented label="Period" value={days} options={PERIODS.map((d) => ({ id: d, label: `${d} days` }))} onChange={setDays} />
        <Segmented label="Product" value={product} options={PRODUCTS} onChange={setProduct} />
        {report && <span className="muted small">{shortDate(report.period.from)} to {shortDate(report.period.to)}, compared with the {report.period.days} days before</span>}
      </div>

      {report?.demoData && <p className="notice notice-info" role="note">Demo data. {report.note.replace(/^Demo data: /, "").replace(/^./, (c) => c.toUpperCase())}</p>}
      <NoticeBar notice={notice} />

      {!report ? <div className="boot" aria-busy="true" /> : (
        <>
          <Kpis report={report} />
          <Insights report={report} />
          <Section title="Daily trend"><Trend report={report} /></Section>
          <Section title="Supplier scorecard"><Scorecard rows={report.suppliers} /></Section>
          <div className="report-grid">
            {report.sectors.length > 0 && (
              <Section title="Top 10 flight sectors">
                <RankTable
                  caption="Top flight sectors by bookings"
                  head={["Sector", "Bookings", "Value", "Average fare", "Top supplier"]}
                  rows={report.sectors.map((s) => ({
                    key: `${s.origin}-${s.destination}`, name: `${s.origin} → ${s.destination}`, bar: s.bookings,
                    cells: [count(s.bookings), money(s.value), inr(s.avgFare), s.topSupplier ?? "–"],
                  }))}
                />
              </Section>
            )}
            {report.destinations.length > 0 && (
              <Section title="Top 10 hotel destinations">
                <RankTable
                  caption="Top hotel destinations by value"
                  head={["City", "Room nights", "Value", "Average nightly rate", "Top supplier"]}
                  rows={report.destinations.map((d) => ({
                    key: d.city, name: d.city, bar: d.value,
                    cells: [count(d.roomNights), money(d.value), inr(d.avgNightlyRate), d.topSupplier ?? "–"],
                  }))}
                />
              </Section>
            )}
          </div>
          <Section title="Why bookings failed"><Failures report={report} /></Section>
        </>
      )}
    </main>
  );
}

function Segmented<T extends string | number>({ label, value, options, onChange }:
  { label: string; value: T; options: ReadonlyArray<{ id: T; label: string }>; onChange: (v: T) => void }) {
  return (
    <div className="seg" role="radiogroup" aria-label={label}>
      {options.map((o) => (
        <button key={String(o.id)} type="button" role="radio" aria-checked={o.id === value} className={o.id === value ? "on" : ""} onClick={() => onChange(o.id)}>
          {o.label}
        </button>
      ))}
    </div>
  );
}

function Delta({ value, inverse = false }: { value: number | null; inverse?: boolean }) {
  if (value === null) return null;
  const good = inverse ? value < 0 : value > 0;
  return <span className={`delta ${value === 0 ? "" : good ? "up" : "down"}`}>{value > 0 ? "▲" : value < 0 ? "▼" : ""} {Math.abs(value).toFixed(1)}% vs previous</span>;
}

function Kpis({ report }: { report: SupplierReport }) {
  const t = report.totals;
  const tiles = [
    { label: "Booking value", value: money(t.value), delta: <Delta value={t.valueChangePct} /> },
    { label: "Bookings", value: count(t.bookings), delta: <Delta value={t.bookingsChangePct} /> },
    { label: "Margin", value: money(t.margin), delta: <Delta value={t.marginChangePct} /> },
    { label: "Margin rate", value: pct(t.marginPct, 2), delta: <span className="muted small">of booking value</span> },
    { label: "Average booking", value: inr(t.avgValue), delta: null },
    { label: "Search to booking", value: pct(t.conversionPct, 2), delta: <span className="muted small">of searches book</span> },
    { label: "Failed bookings", value: pct(t.failedPct), delta: <span className="muted small">of attempts</span> },
    { label: "Paid with points", value: pct(t.pointsValuePct), delta: <span className="muted small">of booking value</span> },
  ];
  return (
    <div className="kpis">
      {tiles.map((k) => (
        <div key={k.label} className="kpi">
          <span className="muted small">{k.label}</span>
          <span className="kpi-num">{k.value}</span>
          {k.delta}
        </div>
      ))}
    </div>
  );
}

/** A few plain-language call-outs, so the page answers "what should I look at?" before the tables. */
export function insightsFor(r: SupplierReport): string[] {
  const s = r.suppliers;
  if (s.length === 0) return [];
  const by = <K extends keyof SupplierScore>(k: K, dir: 1 | -1) => [...s].sort((a, b) => dir * ((a[k] as number) - (b[k] as number)))[0]!;
  const top = by("value", -1);
  const richest = by("marginPct", -1);
  const shakiest = by("uptimePct", 1);
  const drift = by("priceChangePct", -1);
  const out = [
    `${top.name} carries ${pct(top.share)} of booking value.`,
    `${richest.name} earns the best margin rate, ${pct(richest.marginPct, 2)}.`,
  ];
  if (shakiest.uptimePct < 99.9) out.push(`${shakiest.name} is below the 99.9% uptime target at ${pct(shakiest.uptimePct, 2)}; its slowest searches take ${(shakiest.p95Ms / 1000).toFixed(1)} s.`);
  if (drift.priceChangePct >= 4) out.push(`${drift.name} changes price at checkout on ${pct(drift.priceChangePct)} of bookings, which costs conversions.`);
  const paused = s.filter((x) => x.healthNow === "OPEN");
  if (paused.length) out.push(`Paused right now after errors: ${paused.map((x) => x.name).join(", ")}.`);
  return out;
}

function Insights({ report }: { report: SupplierReport }) {
  const items = insightsFor(report);
  if (!items.length) return null;
  return (
    <section className="card insights" aria-label="What stands out">
      <h2>What stands out</h2>
      <ul>{items.map((i) => <li key={i}>{i}</li>)}</ul>
    </section>
  );
}

const SERIES = "#257de0";

function Trend({ report }: { report: SupplierReport }) {
  const [metric, setMetric] = useState<MetricId>("value");
  const [hover, setHover] = useState<number | null>(null);
  const [asTable, setAsTable] = useState(false);
  const fmt = METRICS.find((m) => m.id === metric)!.format;
  const data = report.daily;
  const max = Math.max(1, ...data.map((d) => d[metric]));
  const scaleMax = niceMax(max);
  const W = 720, H = 200, left = 64, bottom = 24, top = 8;
  const plotW = W - left - 8, plotH = H - bottom - top;
  const slot = plotW / data.length;
  const gap = Math.min(2, slot * 0.3);
  const barW = Math.max(1, slot - gap);
  const y = (v: number) => top + plotH - (v / scaleMax) * plotH;
  const ticks = [0, 0.5, 1].map((f) => f * scaleMax);
  const labelEvery = Math.ceil(data.length / 8);
  const h = hover === null ? null : data[hover];

  return (
    <div>
      <div className="trend-tools">
        <Segmented label="Measure" value={metric} options={METRICS} onChange={setMetric} />
        <button type="button" className="link" onClick={() => setAsTable(!asTable)}>{asTable ? "Show chart" : "Show as table"}</button>
      </div>
      {asTable ? (
        <div className="table-scroll">
          <table className="table table-compact">
            <caption className="sr-only">Daily bookings, value and margin</caption>
            <thead><tr><th scope="col">Day</th><th scope="col">Bookings</th><th scope="col">Value</th><th scope="col">Margin</th></tr></thead>
            <tbody>{data.map((d) => <tr key={d.date}><th scope="row">{shortDate(d.date)}</th><td>{count(d.bookings)}</td><td>{inr(d.value)}</td><td>{inr(d.margin)}</td></tr>)}</tbody>
          </table>
        </div>
      ) : (
        <div className="chart" onMouseLeave={() => setHover(null)}>
          <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label={`${METRICS.find((m) => m.id === metric)!.label} per day`}>
            {ticks.map((t) => (
              <g key={t}>
                <line x1={left} x2={W - 8} y1={y(t)} y2={y(t)} stroke="#e5e7eb" strokeWidth={1} />
                <text x={left - 8} y={y(t) + 4} textAnchor="end" className="axis">{fmt(t)}</text>
              </g>
            ))}
            {data.map((d, i) => {
              const x = left + i * slot + gap / 2;
              return (
                <g key={d.date}>
                  <path d={barPath(x, y(d[metric]), barW, top + plotH - y(d[metric]))} fill={SERIES} opacity={hover === null || hover === i ? 1 : 0.45} />
                  {i % labelEvery === 0 && <text x={x + barW / 2} y={H - 6} textAnchor="middle" className="axis">{shortDate(d.date)}</text>}
                  <rect x={left + i * slot} y={top} width={slot} height={plotH} fill="transparent" onMouseEnter={() => setHover(i)} data-testid="bar-hit" />
                </g>
              );
            })}
          </svg>
          {h && hover !== null && (
            <div className="tip" role="status" style={{ left: `${((left + (hover + 0.5) * slot) / W) * 100}%` }}>
              <strong>{shortDate(h.date)}</strong>
              <span>{count(h.bookings)} bookings</span>
              <span>{inr(h.value)} value</span>
              <span>{inr(h.margin)} margin</span>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

/** A bar with its data end rounded and its base square on the axis. */
function barPath(x: number, y: number, w: number, h: number) {
  const r = Math.min(4, w / 2, h);
  return `M${x},${y + h} V${y + r} Q${x},${y} ${x + r},${y} H${x + w - r} Q${x + w},${y} ${x + w},${y + r} V${y + h} Z`;
}

function niceMax(v: number) {
  const step = 10 ** Math.floor(Math.log10(v));
  return Math.ceil(v / step) * step;
}

function Scorecard({ rows }: { rows: SupplierScore[] }) {
  const maxShare = Math.max(1, ...rows.map((r) => r.share));
  return (
    <div className="table-scroll">
      <table className="table table-compact scorecard">
        <caption className="sr-only">Supplier scorecard</caption>
        <thead>
          <tr>
            <th scope="col">Supplier</th><th scope="col">Bookings</th><th scope="col">Value</th><th scope="col">Share of value</th>
            <th scope="col">Margin</th><th scope="col">Uptime</th><th scope="col">Search time (typical / slowest 5%)</th>
            <th scope="col">Errors</th><th scope="col">Confirmed</th><th scope="col">Price changed at checkout</th>
            <th scope="col">Searches per booking</th><th scope="col">Right now</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((s) => {
            const up = uptimeStatus(s.uptimePct);
            const health = s.healthNow ? HEALTH[s.healthNow] : null;
            return (
              <tr key={s.id}>
                <th scope="row">{s.name}<span className="muted small block">{s.product === "FLIGHTS" ? "Flights" : "Hotels"}</span></th>
                <td>{count(s.bookings)}</td>
                <td>{money(s.value)}<Delta value={s.valueChangePct} /></td>
                <td><span className="inline-bar"><span style={{ width: `${(s.share / maxShare) * 100}%` }} /></span>{pct(s.share)}</td>
                <td>{money(s.margin)}<span className="muted small block">{pct(s.marginPct, 2)}</span></td>
                <td>{pct(s.uptimePct, 2)}<span className={`pill ${up.tone} block-pill`}>{up.label}</span></td>
                <td>{(s.p50Ms / 1000).toFixed(2)} s / {(s.p95Ms / 1000).toFixed(2)} s</td>
                <td>{pct(s.errorPct, 2)}</td>
                <td>{pct(s.confirmPct)}<span className="muted small block">in {s.confirmSeconds} s</span></td>
                <td>{pct(s.priceChangePct)}</td>
                <td>{count(s.lookToBook)}</td>
                <td>{health ? <span className={`pill ${health.tone}`}>{health.label}</span> : <span className="muted small">–</span>}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

function RankTable({ caption, head, rows }: { caption: string; head: string[]; rows: Array<{ key: string; name: string; bar: number; cells: string[] }> }) {
  const max = Math.max(1, ...rows.map((r) => r.bar));
  return (
    <table className="table table-compact rank">
      <caption className="sr-only">{caption}</caption>
      <thead><tr><th scope="col">#</th>{head.map((h) => <th key={h} scope="col">{h}</th>)}</tr></thead>
      <tbody>
        {rows.map((r, i) => (
          <tr key={r.key}>
            <td className="muted">{i + 1}</td>
            <th scope="row">{r.name}<span className="inline-bar wide"><span style={{ width: `${(r.bar / max) * 100}%` }} /></span></th>
            {r.cells.map((c, j) => <td key={j}>{c}</td>)}
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function Failures({ report }: { report: SupplierReport }) {
  const total = report.failures.reduce((a, f) => a + f.count, 0) || 1;
  const max = Math.max(1, ...report.failures.map((f) => f.count));
  return (
    <ul className="hbars">
      {report.failures.map((f) => (
        <li key={f.reason}>
          <span>{f.reason}</span>
          <span className="inline-bar wide"><span style={{ width: `${(f.count / max) * 100}%` }} /></span>
          <span className="num">{count(f.count)} <span className="muted small">({pct((f.count / total) * 100, 0)})</span></span>
        </li>
      ))}
    </ul>
  );
}

function downloadCsv(r: SupplierReport, who: string) {
  const cols: Array<keyof SupplierScore> = ["name", "product", "bookings", "value", "margin", "marginPct", "share", "uptimePct", "p50Ms", "p95Ms", "errorPct", "confirmPct", "confirmSeconds", "priceChangePct", "lookToBook", "healthNow"];
  const esc = (v: unknown) => `"${String(v ?? "").replace(/"/g, '""')}"`;
  const csv = [cols.join(","), ...r.suppliers.map((s) => cols.map((c) => esc(s[c])).join(","))].join("\n");
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([csv], { type: "text/csv" }));
  a.download = `supplier-report-${who.toLowerCase().replace(/[^a-z0-9]+/g, "-")}-${r.period.from}-to-${r.period.to}.csv`;
  a.click();
  URL.revokeObjectURL(a.href);
}
