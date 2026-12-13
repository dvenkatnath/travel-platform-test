import { useEffect, useState } from "react";
import { api, SignedOut, type Supplier } from "../api";
import { NoticeBar, ReadOnly, Section, type Notice } from "../components/ui";
import type { PageProps } from "./types";

const HEALTH: Record<string, { label: string; tone: string }> = {
  CLOSED: { label: "Healthy", tone: "pill-green" },
  HALF_OPEN: { label: "Recovering", tone: "pill-amber" },
  OPEN: { label: "Paused after errors", tone: "pill-red" },
};

const STEPS = [
  "Register the supplier and store its credentials in the vault",
  "Map its fields and codes to the platform model (configuration, not code)",
  "Pass the standard certification tests: search, price, book, cancel",
  "Canary on a small share of searches",
  "Switch on for the banks that want it",
];

export function SuppliersPage({ me, onSignedOut }: PageProps) {
  const canEdit = me.roles.includes("suppliers");
  const [rows, setRows] = useState<Supplier[] | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [notice, setNotice] = useState<Notice>(null);

  const fail = (e: unknown) => { if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message }); };
  useEffect(() => { api.suppliers().then(setRows).catch(fail); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const toggle = async (s: Supplier) => {
    setBusy(s.id);
    setNotice(null);
    try {
      const updated = await api.switchSupplier(s.id, !s.enabled);
      setRows((rows ?? []).map((r) => (r.id === s.id ? { ...r, enabled: updated.enabled } : r)));
      setNotice({ kind: "ok", text: `${s.displayName} is ${updated.enabled ? "on: its fares appear in new searches" : "off: no new searches, existing bookings stay serviceable"}.` });
    } catch (e) {
      fail(e);
    } finally {
      setBusy(null);
    }
  };

  const on = (rows ?? []).filter((r) => r.enabled).length;

  return (
    <main className="page">
      <div className="page-head">
        <div>
          <h1>Suppliers</h1>
          <p className="muted">Switch suppliers on or off for {me.tenantName}. Turning one off keeps existing bookings serviceable.</p>
        </div>
      </div>
      {!canEdit && <ReadOnly role="suppliers" />}
      <NoticeBar notice={notice} />
      {rows && on === 0 && <p className="notice notice-error" role="alert">Every supplier is off, so customers will see no flights.</p>}
      <table className="table">
        <thead>
          <tr><th scope="col">Supplier</th><th scope="col">Fares it can sell</th><th scope="col">Health right now</th><th scope="col">Status for this bank</th></tr>
        </thead>
        <tbody>
          {rows === null && !notice && <tr><td colSpan={4} aria-busy="true">Loading…</td></tr>}
          {(rows ?? []).map((s) => {
            const health = HEALTH[s.circuit] ?? { label: s.circuit, tone: "" };
            return (
              <tr key={s.id} data-supplier={s.id}>
                <th scope="row">
                  <strong>{s.displayName}</strong>
                  <span className="muted small block">{s.id}{s.version ? ` · connector ${s.version}` : ""}</span>
                </th>
                <td className="small">{s.fareTypes.map((f) => f.toLowerCase().replace(/_/g, " ")).join(", ") || "–"}</td>
                <td><span className={`pill ${health.tone}`}>{health.label}</span></td>
                <td>
                  <button type="button" className={s.enabled ? "toggle is-on" : "toggle"} aria-pressed={s.enabled} aria-label={`${s.displayName} for this bank`}
                    disabled={!canEdit || busy !== null} onClick={() => toggle(s)}>
                    {busy === s.id ? "…" : s.enabled ? "On" : "Off"}
                  </button>
                  <span className="muted small block">{s.enabled ? "In search results" : "Servicing existing bookings only"}</span>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
      <p className="muted small">Health comes from each connector's circuit breaker: after repeated errors a supplier is paused automatically and retried shortly after.</p>

      <Section title="Adding a supplier" aside={<span className="muted small">Built from the standard connector kit, typically 2 to 3 weeks</span>}>
        <ol className="steps">
          {STEPS.map((s, i) => <li key={s}><span className="step-num">{i + 1}</span>{s}</li>)}
        </ol>
      </Section>
    </main>
  );
}
