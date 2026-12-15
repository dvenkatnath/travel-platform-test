import { useCallback, useEffect, useState } from "react";
import { api, SignedOut, type Me } from "./api";
import { Activity } from "./pages/Activity";
import { AllBanks } from "./pages/AllBanks";
import { BrandingPage } from "./pages/BrandingPage";
import { LayoutPage } from "./pages/LayoutPage";
import { ReportsPage } from "./pages/ReportsPage";
import { RulesPage } from "./pages/RulesPage";
import { SignIn } from "./pages/SignIn";
import { SuppliersPage } from "./pages/SuppliersPage";
import { UsersPage } from "./pages/UsersPage";

export const PAGES = [
  { id: "branding", label: "Theme and branding" },
  { id: "layout", label: "Home layout" },
  { id: "rules", label: "Search rules" },
  { id: "suppliers", label: "Suppliers" },
  { id: "reports", label: "Supplier reports" },
  { id: "users", label: "Users and rights" },
  { id: "activity", label: "Recent changes" },
] as const;

type PageId = (typeof PAGES)[number]["id"];

const pageFromHash = (): PageId => {
  const id = window.location.hash.replace("#", "");
  return (PAGES.find((p) => p.id === id)?.id ?? "branding") as PageId;
};

type Boot = { kind: "loading" } | { kind: "signed-out" } | { kind: "error"; message: string } | { kind: "ready"; me: Me };

export function App() {
  const [boot, setBoot] = useState<Boot>({ kind: "loading" });
  const [page, setPage] = useState<PageId>(pageFromHash);

  const loadMe = useCallback(() => {
    api.me()
      .then((me) => setBoot({ kind: "ready", me }))
      .catch((e: unknown) => setBoot(e instanceof SignedOut ? { kind: "signed-out" } : { kind: "error", message: (e as Error).message }));
  }, []);

  useEffect(loadMe, [loadMe]);

  useEffect(() => {
    const onHash = () => setPage(pageFromHash());
    window.addEventListener("hashchange", onHash);
    return () => window.removeEventListener("hashchange", onHash);
  }, []);

  const signedOut = useCallback(() => setBoot({ kind: "signed-out" }), []);

  if (boot.kind === "loading") return <div className="boot" aria-busy="true" />;
  if (boot.kind === "signed-out") return <SignIn />;
  if (boot.kind === "error") return <main className="signin"><p role="alert">{boot.message}</p></main>;

  const { me } = boot;
  const logout = () => api.logout().finally(signedOut);
  const props = { me, onSignedOut: signedOut };
  const allBanks = () => {
    api.exitTenant().then(loadMe).catch((e: unknown) => (e instanceof SignedOut ? signedOut() : loadMe()));
  };
  const entered = () => {
    window.location.hash = "#branding";
    setPage("branding");
    loadMe();
  };
  const foot = (
    <div className="nav-foot">
      <span className="who">{me.name}</span>
      <span className="muted small">{me.title}</span>
      <button type="button" className="link" onClick={logout}>Sign out</button>
    </div>
  );

  // The platform team starts on every bank, then opens one.
  if (me.platform && !me.tenant) {
    return (
      <div className="shell">
        <nav aria-label="Console" className="nav">
          <span className="nav-title">Travel console</span>
          <a href="#" aria-current={page === "reports" ? undefined : "page"}>All banks</a>
          <a href="#reports" aria-current={page === "reports" ? "page" : undefined}>Supplier reports</a>
          <span className="nav-soon">Suppliers (platform)</span>
          <span className="nav-soon">Onboard a bank</span>
          {foot}
        </nav>
        <div className="main">
          <header className="topbar"><span className="pill pill-strong">Platform team</span></header>
          {page === "reports"
            ? <ReportsPage me={me} onSignedOut={signedOut} scope="platform" />
            : <AllBanks me={me} onSignedOut={signedOut} onEnter={entered} />}
        </div>
      </div>
    );
  }

  return (
    <div className="shell">
      <nav aria-label="Console" className="nav">
        <span className="nav-title">Travel console</span>
        {me.platform && <button type="button" className="link nav-back" onClick={allBanks}>← All banks</button>}
        {PAGES.map((p) => (
          <a key={p.id} href={`#${p.id}`} aria-current={page === p.id ? "page" : undefined}>{p.label}</a>
        ))}
        <span className="nav-soon">Offers and points</span>
        <span className="nav-soon">Bookings</span>
        {foot}
      </nav>
      <div className="main">
        {me.platform && (
          <div className="platform-bar" role="status">
            <span>You are managing <strong>{me.tenantName}</strong> as the platform team. {me.tenantName} can see your changes in Recent changes.</span>
            <button type="button" className="btn btn-secondary btn-small" onClick={allBanks}>Back to all banks</button>
          </div>
        )}
        <header className="topbar">
          <span className="pill pill-strong" data-testid="tenant">Tenant: {me.tenantName}</span>
          <span className="pill pill-green">Own database · Mumbai, DR Hyderabad</span>
        </header>
        {page === "branding" && <BrandingPage {...props} />}
        {page === "layout" && <LayoutPage {...props} />}
        {page === "rules" && <RulesPage {...props} />}
        {page === "suppliers" && <SuppliersPage {...props} />}
        {page === "reports" && <ReportsPage {...props} />}
        {page === "users" && <UsersPage {...props} />}
        {page === "activity" && <Activity {...props} />}
      </div>
    </div>
  );
}
