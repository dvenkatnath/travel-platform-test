import { useEffect, useMemo, useState } from "react";
import { api, SignedOut, type Experience, type LayoutVersion, type WidgetType } from "../api";
import { ALL_WIDGETS, THEMES, WIDGETS, previewExperience, themeById } from "../brand";
import { Preview } from "../components/Preview";
import { NoticeBar, ReadOnly, Section, type Notice } from "../components/ui";
import type { PageProps } from "./types";

interface Draft { order: WidgetType[]; shown: WidgetType[] }

const draftFrom = (widgets: WidgetType[]): Draft => ({
  order: [...widgets, ...ALL_WIDGETS.filter((w) => !widgets.includes(w))],
  shown: [...widgets],
});

export const widgetsOf = (d: Draft) => d.order.filter((w) => d.shown.includes(w));

const when = (iso: string) => new Date(iso).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });

export function LayoutPage({ me, onSignedOut }: PageProps) {
  const canEdit = me.roles.includes("branding");
  const [base, setBase] = useState<Experience | null>(null);
  const [versions, setVersions] = useState<LayoutVersion[]>([]);
  const [draft, setDraft] = useState<Draft | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<Notice>(null);

  const fail = (e: unknown) => { if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message }); };
  const load = () =>
    Promise.all([api.experience(), api.layouts()]).then(([e, v]) => {
      setBase(e);
      setVersions([...v].sort((a, b) => b.version - a.version));
      setDraft(draftFrom(e.layout.widgets));
    }).catch(fail);
  useEffect(() => { void load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const preview = useMemo(() => (base && draft ? previewExperience(base, base.branding, widgetsOf(draft)) : null), [base, draft]);

  if (!base || !draft || !preview) {
    return <main className="page"><h1>Home layout</h1><NoticeBar notice={notice} />{!notice && <div className="boot" aria-busy="true" />}</main>;
  }

  const widgets = widgetsOf(draft);
  const dirty = widgets.join() !== base.layout.widgets.join();
  const move = (i: number, d: number) => {
    const j = i + d;
    if (j < 0 || j >= draft.order.length) return;
    const order = [...draft.order];
    [order[i], order[j]] = [order[j]!, order[i]!];
    setDraft({ ...draft, order });
  };
  const toggle = (w: WidgetType) => {
    if (w === "SEARCH") return;
    setDraft({ ...draft, shown: draft.shown.includes(w) ? draft.shown.filter((x) => x !== w) : [...draft.shown, w] });
  };

  const run = async (label: string, action: () => Promise<unknown>) => {
    setBusy(true);
    setNotice(null);
    try {
      await action();
      await load();
      setNotice({ kind: "ok", text: label });
    } catch (e) {
      fail(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <main className="page">
      <div className="page-head">
        <div>
          <h1>Home layout</h1>
          <p className="muted">Compose the home screen from widgets. Show, hide and reorder them; the preview updates as you go.</p>
        </div>
        <span className="pill">Theme: {themeById(base.branding.theme).name}</span>
      </div>
      {!canEdit && <ReadOnly role="the home layout" />}
      <div className="split">
        <div className="stack">
          <Section title="1. Start from a preset">
            <p className="muted small">Each theme comes with a starting layout. Pick one, then adjust below.</p>
            <div className="chips">
              {THEMES.map((t) => (
                <button key={t.id} type="button" className="chip" disabled={!canEdit} aria-pressed={widgets.join() === t.preset.join()}
                  onClick={() => setDraft(draftFrom(t.preset))}>{t.name}</button>
              ))}
            </div>
          </Section>

          <Section title="2. Arrange widgets">
            <ol className="widget-list">
              {draft.order.map((w, i) => {
                const shown = draft.shown.includes(w);
                return (
                  <li key={w} className={shown ? "widget-row" : "widget-row is-hidden"} data-widget={w}>
                    <span className="pos">{i + 1}</span>
                    <span className="grow">
                      <strong>{WIDGETS[w].name}</strong>
                      <span className="muted small">{WIDGETS[w].description}</span>
                    </span>
                    {w === "SEARCH" && <span className="pill">Required</span>}
                    <span className="actions">
                      <button type="button" className="icon-btn" aria-label={`Move ${WIDGETS[w].name} up`} disabled={!canEdit || i === 0} onClick={() => move(i, -1)}>↑</button>
                      <button type="button" className="icon-btn" aria-label={`Move ${WIDGETS[w].name} down`} disabled={!canEdit || i === draft.order.length - 1} onClick={() => move(i, 1)}>↓</button>
                      <button type="button" className={shown ? "toggle is-on" : "toggle"} aria-pressed={shown} aria-label={`Show ${WIDGETS[w].name}`}
                        disabled={!canEdit || w === "SEARCH"} onClick={() => toggle(w)}>{shown ? "Shown" : "Hidden"}</button>
                    </span>
                  </li>
                );
              })}
            </ol>
            <p className="muted small">Price, checkout and payment screens are not widgets: they stay fixed so fares and fees always show the same way.</p>
          </Section>

          <section className="card card-row">
            <div>
              <h2>3. Publish</h2>
              <span className="muted small">Live: version {base.layout.version}. Saved as settings for this bank, not code; web and app read the same layout.</span>
            </div>
            <div className="actions">
              <button type="button" className="btn btn-secondary" disabled={!canEdit || !dirty || busy}
                onClick={() => run("Saved as a draft version. Make it live from the history below.", () => api.saveLayout(widgets, false, "Draft from console"))}>
                Save draft
              </button>
              <button type="button" className="btn btn-primary" disabled={!canEdit || !dirty || busy}
                onClick={() => run("Published. Customers see the new home screen the next time they open travel.", () => api.saveLayout(widgets, true, "Published from console"))}>
                {busy ? "Saving…" : "Publish to app"}
              </button>
            </div>
          </section>
          <NoticeBar notice={notice} />

          <Section title="Version history">
            <table className="table">
              <thead><tr><th scope="col">Version</th><th scope="col">Widgets</th><th scope="col">Saved</th><th scope="col"><span className="sr-only">Actions</span></th></tr></thead>
              <tbody>
                {versions.map((v) => (
                  <tr key={v.version}>
                    <th scope="row">{v.version} {v.active && <span className="pill pill-green">Live</span>}</th>
                    <td>{v.widgets.map((w) => WIDGETS[w].name).join(", ")}</td>
                    <td className="small">{when(v.createdAt)}{v.note ? ` · ${v.note}` : ""}</td>
                    <td className="actions">
                      <button type="button" className="btn btn-small btn-secondary" onClick={() => setDraft(draftFrom(v.widgets))}>Edit from this</button>
                      {!v.active && (
                        <button type="button" className="btn btn-small btn-secondary" disabled={!canEdit || busy}
                          onClick={() => run(`Version ${v.version} is live again.`, () => api.activateLayout(v.version))}>Make live</button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Section>
        </div>
        <Preview experience={preview} />
      </div>
    </main>
  );
}
