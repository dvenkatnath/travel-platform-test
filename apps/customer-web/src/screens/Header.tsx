import type { Experience } from "../api";

const SIGN_OUT_STYLE = {
  background: "none", border: "var(--pill-border)", borderRadius: "var(--chip-radius)", color: "inherit",
  font: "inherit", fontSize: 12, padding: "4px 10px", cursor: "pointer",
} as const;

/** Demo only: ends the session, then reloads so the app shows the customer picker again. */
function signOut() {
  fetch("/api/session/logout", { method: "POST", credentials: "same-origin" })
    .catch(() => undefined)
    .finally(() => window.location.assign("/"));
}

export function Header({ experience, onBack, title, showSignOut }: {
  experience: Experience; onBack?: (() => void) | undefined; title?: string; showSignOut?: boolean;
}) {
  const { tenant, branding } = experience;
  return (
    <header className="header">
      {onBack ? (
        <button className="back" onClick={onBack} aria-label="Back">←</button>
      ) : branding.logoUrl ? (
        <img className="logo" src={branding.logoUrl} alt={tenant.displayName} />
      ) : (
        <span className="monogram" aria-hidden="true">{tenant.displayName.charAt(0)}</span>
      )}
      <span className="header-title">{title ?? `${tenant.displayName} Travel`}</span>
      <span className="pill">{branding.pointsName}</span>
      {showSignOut && <button className="signout" onClick={signOut} style={SIGN_OUT_STYLE}>Sign out</button>}
    </header>
  );
}
