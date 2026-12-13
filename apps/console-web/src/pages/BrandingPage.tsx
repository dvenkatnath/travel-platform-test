import { useEffect, useMemo, useState } from "react";
import { api, SignedOut, type Branding, type Experience } from "../api";
import {
  ACCENT_SWATCHES, BODY_FONTS, HEADING_FONTS, HEX, MIN_PRIMARY_CONTRAST, PRIMARY_SWATCHES, THEMES, contrastWithWhite, fontStack,
  previewExperience, themeById,
} from "../brand";
import { Preview } from "../components/Preview";
import { NoticeBar, ReadOnly, Section, type Notice } from "../components/ui";
import type { PageProps } from "./types";

const toDraft = (e: Experience): Branding => ({
  theme: e.branding.theme, primaryColor: e.branding.primaryColor, accentColor: e.branding.accentColor,
  logoUrl: e.branding.logoUrl, headingFont: e.branding.headingFont ?? null, bodyFont: e.branding.bodyFont ?? null,
  pointsName: e.branding.pointsName,
  pointsDisplay: e.branding.pointsDisplay ?? { mode: "OFF_FARE", earnPercent: "2" },
});

const SAMPLE_FARE = 6000;

/** "₹180" back on a ₹6,000 fare at 3%: what the earn rate means in money. */
const earnBack = (percent: string) => Math.floor((SAMPLE_FARE * Number(percent)) / 100);
const validPercent = (p: string) => /^\d{1,2}(\.\d{1,2})?$/.test(p) && Number(p) > 0 && Number(p) <= 20;

function ColourPicker({ label, value, swatches, onChange, disabled }: {
  label: string; value: string; swatches: Array<{ hex: string; label: string }>; onChange: (hex: string) => void; disabled: boolean;
}) {
  const [text, setText] = useState(value);
  useEffect(() => setText(value), [value]);
  return (
    <fieldset className="field" disabled={disabled}>
      <legend>{label}</legend>
      <div className="swatches">
        {swatches.map((s) => (
          <button key={s.hex} type="button" className="swatch" aria-label={s.label} aria-pressed={value.toUpperCase() === s.hex}
            style={{ background: s.hex }} onClick={() => onChange(s.hex)} />
        ))}
        <input className="hex" aria-label={`${label} hex`} value={text} maxLength={7}
          onChange={(e) => { setText(e.target.value); if (HEX.test(e.target.value)) onChange(e.target.value.toUpperCase()); }} />
      </div>
    </fieldset>
  );
}

function FontPicker({ label, value, fonts, themeDefault, onChange, disabled }: {
  label: string; value: string | null; fonts: string[]; themeDefault: string; onChange: (f: string | null) => void; disabled: boolean;
}) {
  return (
    <fieldset className="field" disabled={disabled}>
      <legend>{label}</legend>
      <div className="chips">
        <button type="button" className="chip" aria-pressed={value === null} onClick={() => onChange(null)}
          style={{ fontFamily: fontStack(themeDefault) }}>Theme default ({themeDefault})</button>
        {fonts.map((f) => (
          <button key={f} type="button" className="chip" aria-pressed={value === f} onClick={() => onChange(f)}
            style={{ fontFamily: fontStack(f) }}>{f}</button>
        ))}
      </div>
    </fieldset>
  );
}

export function BrandingPage({ me, onSignedOut }: PageProps) {
  const canEdit = me.roles.includes("branding");
  const [base, setBase] = useState<Experience | null>(null);
  const [draft, setDraft] = useState<Branding | null>(null);
  const [usePreset, setUsePreset] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<Notice>(null);

  const load = () =>
    api.experience().then((e) => { setBase(e); setDraft(toDraft(e)); }).catch((e: unknown) => {
      if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message });
    });
  useEffect(() => { void load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const themeChanged = !!base && !!draft && base.branding.theme !== draft.theme;
  const preview = useMemo(() => {
    if (!base || !draft) return null;
    return previewExperience(base, draft, themeChanged && usePreset ? themeById(draft.theme).preset : undefined);
  }, [base, draft, themeChanged, usePreset]);

  if (!base || !draft || !preview) {
    return <main className="page"><h1>Theme and branding</h1><NoticeBar notice={notice} />{!notice && <div className="boot" aria-busy="true" />}</main>;
  }

  const set = (patch: Partial<Branding>) => { setDraft({ ...draft, ...patch }); setNotice(null); };
  const contrast = contrastWithWhite(draft.primaryColor);
  const tooLight = contrast < MIN_PRIMARY_CONTRAST;
  const dirty = JSON.stringify(draft) !== JSON.stringify(toDraft(base)) || (themeChanged && usePreset);
  const theme = themeById(draft.theme);

  const publish = async () => {
    setBusy(true);
    setNotice(null);
    try {
      await api.saveBranding(draft);
      if (themeChanged && usePreset) await api.switchTheme(draft.theme, true);
      await load();
      setUsePreset(false);
      setNotice({ kind: "ok", text: "Published. Customers see the new look the next time they open travel." });
    } catch (e) {
      if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message });
    } finally {
      setBusy(false);
    }
  };

  return (
    <main className="page">
      <div className="page-head">
        <div>
          <h1>Theme and branding</h1>
          <p className="muted">Pick a theme, apply your brand, check the preview, then publish.</p>
        </div>
      </div>
      {!canEdit && <ReadOnly role="branding" />}
      <div className="split">
        <div className="stack">
          <Section title="1. Choose a theme">
            <div className="theme-grid">
              {THEMES.map((t) => (
                <button key={t.id} type="button" className="theme-card" aria-pressed={draft.theme === t.id} disabled={!canEdit}
                  onClick={() => set({ theme: t.id })}>
                  <span className="thumb" style={{ background: t.thumb.bg }}>
                    <span className="thumb-head" style={{ background: t.thumb.dark ? draft.accentColor : draft.primaryColor }} />
                    <span className="thumb-card" style={{ background: t.thumb.card, border: t.thumb.line, borderRadius: t.thumb.radius }} />
                    <span className="thumb-card" style={{ background: t.thumb.card, border: t.thumb.line, borderRadius: t.thumb.radius }} />
                    <span className="thumb-btn" style={{ background: t.thumb.dark ? draft.accentColor : draft.primaryColor, borderRadius: t.thumb.radius }} />
                  </span>
                  <strong>{t.name}</strong>
                  <span className="muted small">{t.description}</span>
                </button>
              ))}
            </div>
            {themeChanged && (
              <label className="check">
                <input type="checkbox" checked={usePreset} disabled={!canEdit} onChange={(e) => setUsePreset(e.target.checked)} />
                Also use the {theme.name} starting home layout ({theme.preset.length} widgets)
              </label>
            )}
          </Section>

          <Section title="2. Apply your brand">
            <ColourPicker label="Primary colour" value={draft.primaryColor} swatches={PRIMARY_SWATCHES} disabled={!canEdit}
              onChange={(hex) => set({ primaryColor: hex })} />
            <p className={tooLight ? "notice notice-error" : "muted small"} role={tooLight ? "alert" : undefined}>
              {tooLight
                ? `White text on ${draft.primaryColor} is hard to read (contrast ${contrast.toFixed(2)}, needs ${MIN_PRIMARY_CONTRAST}). Choose a darker primary colour.`
                : `White text contrast ${contrast.toFixed(1)} : 1, meets WCAG AA.`}
            </p>
            <ColourPicker label="Accent colour (used on dark themes)" value={draft.accentColor} swatches={ACCENT_SWATCHES} disabled={!canEdit}
              onChange={(hex) => set({ accentColor: hex })} />
            <FontPicker label="Heading font" value={draft.headingFont} fonts={HEADING_FONTS} themeDefault={theme.heading} disabled={!canEdit}
              onChange={(f) => set({ headingFont: f })} />
            <FontPicker label="Body font" value={draft.bodyFont} fonts={BODY_FONTS} themeDefault={theme.body} disabled={!canEdit}
              onChange={(f) => set({ bodyFont: f })} />
            <p className="muted small">Mukta also covers Hindi. Bank-licensed font files (WOFF2) can be added for one bank only.</p>
            <div className="form-grid">
              <label className="field">Points programme name
                <input value={draft.pointsName} maxLength={40} disabled={!canEdit} onChange={(e) => set({ pointsName: e.target.value })} />
              </label>
              <label className="field">Logo (https:// address or /assets/ path)
                <input value={draft.logoUrl ?? ""} disabled={!canEdit} placeholder={`/assets/demo/${me.tenant}/logo.svg`}
                  onChange={(e) => set({ logoUrl: e.target.value || null })} />
              </label>
            </div>
          </Section>

          <Section title="3. How fares show points">
            <div className="choice-grid" role="radiogroup" aria-label="How fares show points">
              <label className={draft.pointsDisplay.mode === "OFF_FARE" ? "choice on" : "choice"}>
                <input type="radio" name="pointsDisplay" checked={draft.pointsDisplay.mode === "OFF_FARE"} disabled={!canEdit}
                  onChange={() => set({ pointsDisplay: { ...draft.pointsDisplay, mode: "OFF_FARE" } })} />
                <strong>Money off the fare</strong>
                <span className="muted small">Each fare shows what the customer’s balance can take off it, e.g. “Up to ₹2,000 off with {draft.pointsName}”.</span>
              </label>
              <label className={draft.pointsDisplay.mode === "EARN" ? "choice on" : "choice"}>
                <input type="radio" name="pointsDisplay" checked={draft.pointsDisplay.mode === "EARN"} disabled={!canEdit}
                  onChange={() => set({ pointsDisplay: { ...draft.pointsDisplay, mode: "EARN" } })} />
                <strong>Points earned</strong>
                <span className="muted small">Each fare shows the points the booking earns, e.g. “Earn 450 {draft.pointsName}”.</span>
              </label>
            </div>
            {draft.pointsDisplay.mode === "EARN" && (
              <>
                <label className="field narrow">Earn rate (% of the amount paid, given back as points)
                  <input inputMode="decimal" value={draft.pointsDisplay.earnPercent} disabled={!canEdit} aria-label="Earn rate percent"
                    onChange={(e) => set({ pointsDisplay: { ...draft.pointsDisplay, earnPercent: e.target.value.trim() } })} />
                </label>
                {validPercent(draft.pointsDisplay.earnPercent) ? (
                  <p className="muted small">
                    On a ₹{SAMPLE_FARE.toLocaleString("en-IN")} fare the customer earns ₹{earnBack(draft.pointsDisplay.earnPercent).toLocaleString("en-IN")} in {draft.pointsName}.
                    The number of points uses the rupee value of a point set in your loyalty system, so it always matches what you credit.
                  </p>
                ) : (
                  <p className="notice notice-error" role="alert">Enter an earn rate above 0% and up to 20%, with at most two decimals.</p>
                )}
              </>
            )}
            {draft.pointsDisplay.mode === "OFF_FARE" && (
              <p className="muted small">Uses the customer’s live balance and the rupee value of a point from your loyalty system. Customers can still choose how many points to use at payment.</p>
            )}
          </Section>

          <section className="card card-row">
            <div>
              <h2>4. Publish</h2>
              <span className="muted small">{dirty ? "You have unpublished changes." : "Everything here is live."}</span>
            </div>
            <div className="actions">
              <button type="button" className="btn btn-secondary" disabled={!dirty || busy} onClick={() => { setDraft(toDraft(base)); setUsePreset(false); setNotice(null); }}>
                Discard changes
              </button>
              <button type="button" className="btn btn-primary" disabled={!canEdit || !dirty || busy || tooLight || !draft.pointsName.trim() || !validPercent(draft.pointsDisplay.earnPercent)} onClick={publish}>
                {busy ? "Publishing…" : "Publish to app"}
              </button>
            </div>
          </section>
          <NoticeBar notice={notice} />
        </div>
        <Preview experience={preview} />
      </div>
    </main>
  );
}
