import { useEffect, useState } from "react";
import { api, SignedOut, type Me, type TenantSummary } from "../api";
import { themeById } from "../brand";
import { customerAppUrl } from "../components/Preview";
import { NoticeBar, type Notice } from "../components/ui";
import { STRATEGIES } from "./RulesPage";

interface Props {
  me: Me;
  onSignedOut: () => void;
  /** Called once the session is switched to the chosen bank. */
  onEnter: () => void;
}

const STRATEGY: Record<string, string> = Object.fromEntries(STRATEGIES.map((s) => [s.id, s.name]));

/** Bank logos under /assets/ are served by the customer app. */
const logoSrc = (url: string) => (url.startsWith("/assets/") ? `${customerAppUrl(import.meta.env.VITE_CUSTOMER_APP_URL)}${url}` : url);

const STATUS_TONE: Record<string, string> = { ACTIVE: "pill-green", ONBOARDING: "pill-amber", SUSPENDED: "pill-red" };

const when = (iso: string) =>
  new Date(iso).toLocaleString("en-IN", { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });

/** The platform team's home: every bank on the platform, and a way into each one's console. */
export function AllBanks({ me, onSignedOut, onEnter }: Props) {
  const [rows, setRows] = useState<TenantSummary[] | null>(null);
  const [notice, setNotice] = useState<Notice>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [filter, setFilter] = useState("");

  useEffect(() => {
    api.tenants().then(setRows).catch((e: unknown) => {
      if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message });
    });
  }, [onSignedOut]);

  const enter = async (t: TenantSummary) => {
    setBusy(t.id);
    setNotice(null);
    try {
      await api.enterTenant(t.id);
      onEnter();
    } catch (e) {
      if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message });
      setBusy(null);
    }
  };

  const shown = (rows ?? []).filter((t) => `${t.displayName} ${t.id}`.toLowerCase().includes(filter.trim().toLowerCase()));
  const active = (rows ?? []).filter((t) => t.status === "ACTIVE").length;

  return (
    <main className="page">
      <div className="page-head">
        <div>
          <h1>All banks</h1>
          <p className="muted">Every bank on the platform. Open one to manage its theme, layout, search rules and suppliers. The bank’s change history shows what you do there.</p>
        </div>
        <label className="field field-inline">Find a bank
          <input value={filter} onChange={(e) => setFilter(e.target.value)} placeholder="Name or id" />
        </label>
      </div>
      <NoticeBar notice={notice} />
      {rows && (
        <div className="stat-row" aria-label="Platform summary">
          <div className="stat"><span className="muted small">Banks</span><span className="stat-num">{rows.length}</span></div>
          <div className="stat"><span className="muted small">Live</span><span className="stat-num">{active}</span></div>
          <div className="stat"><span className="muted small">Data</span><span className="stat-num small-num">Own database per bank</span></div>
          <div className="stat"><span className="muted small">Signed in as</span><span className="stat-num small-num">{me.name}</span></div>
        </div>
      )}
      {rows === null && !notice && <div className="boot" aria-busy="true" aria-label="Loading banks" />}
      {rows && shown.length === 0 && <p className="muted">No bank matches “{filter}”.</p>}
      <div className="tenant-grid">
        {shown.map((t) => {
          const b = t.branding;
          return (
            <section key={t.id} className="card tenant-card" aria-label={t.displayName} data-tenant={t.id}>
              <div className="tenant-stripe" style={{ background: b ? `linear-gradient(90deg, ${b.primaryColor} 70%, ${b.accentColor} 70%)` : "var(--line)" }} />
              <div className="card-head">
                <div className="tenant-name">
                  {b?.logoUrl && <img src={logoSrc(b.logoUrl)} alt="" width={28} height={28} />}
                  <div>
                    <h2>{t.displayName}</h2>
                    <span className="muted small">{t.id}</span>
                  </div>
                </div>
                <span className={`pill ${STATUS_TONE[t.status] ?? ""}`}>{t.status === "ACTIVE" ? "Live" : t.status.toLowerCase()}</span>
              </div>
              <dl className="kv">
                <dt>Theme</dt>
                <dd>{b ? themeById(b.theme)?.name ?? b.theme : "–"}</dd>
                <dt>Points</dt>
                <dd>{b ? `${b.pointsName} · ${b.pointsDisplay === "EARN" ? `shown as earned (${b.earnPercent}%)` : "shown as money off"}` : "–"}</dd>
                <dt>Home layout</dt>
                <dd>{t.layout ? `Version ${t.layout.version}, ${t.layout.widgets} widgets` : "–"}</dd>
                <dt>Suppliers</dt>
                <dd>{t.suppliers ? `${t.suppliers.enabled} of ${t.suppliers.total} on` : "Unavailable"}</dd>
                <dt>Search rules</dt>
                <dd>{t.strategy ? STRATEGY[t.strategy] ?? t.strategy : "Unavailable"}</dd>
                <dt>Last change</dt>
                <dd>{t.lastChange ? `${t.lastChange.staffName}, ${when(t.lastChange.at)}` : "None since the console started"}</dd>
              </dl>
              <button type="button" className="btn btn-primary" disabled={busy !== null} onClick={() => enter(t)}>
                {busy === t.id ? "Opening…" : `Manage ${t.displayName}`}
              </button>
            </section>
          );
        })}
      </div>
    </main>
  );
}
