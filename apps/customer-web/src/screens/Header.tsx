import type { Experience } from "../api";

export function Header({ experience, onBack, title }: { experience: Experience; onBack?: (() => void) | undefined; title?: string }) {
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
    </header>
  );
}
