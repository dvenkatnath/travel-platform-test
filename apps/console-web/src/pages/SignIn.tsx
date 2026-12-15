import { useEffect, useState } from "react";
import { api, type DemoBank } from "../api";

/** Demo stand-in for each bank's staff sign-in (their workforce IdP in production). */
export function SignIn() {
  const [banks, setBanks] = useState<DemoBank[] | null>(null);
  const [platform, setPlatform] = useState<DemoBank["staff"]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api.demoBanks().then(setBanks).catch(() => setError("Staff sign-in is unavailable right now."));
    api.platformStaff().then(setPlatform).catch(() => setPlatform([]));
  }, []);

  return (
    <main className="signin">
      <h1>Travel console</h1>
      <p className="muted">Demo sign-in. Each bank's staff sign in through the bank's own identity provider and only ever see their own bank.</p>
      {error && <p role="alert" className="notice notice-error">{error}</p>}
      <div className="bank-grid">
        {platform.length > 0 && (
          <section className="card signin-platform">
            <h2>Platform team</h2>
            <p className="muted small">Sees every bank and can open any of them.</p>
            <ul className="staff-list">
              {platform.map((s) => (
                <li key={s.id}>
                  <a className="btn btn-secondary" href={`/auth/mock/platform-login?staff=${s.id}`}>
                    <strong>{s.name}</strong>
                    <span className="muted small">{s.title}</span>
                  </a>
                </li>
              ))}
            </ul>
          </section>
        )}
        {(banks ?? []).map((b) => (
          <section key={b.id} className="card">
            <h2>{b.displayName}</h2>
            <ul className="staff-list">
              {b.staff.map((s) => (
                <li key={s.id}>
                  <a className="btn btn-secondary" href={`/auth/mock/login?bank=${b.id}&staff=${s.id}`}>
                    <strong>{s.name}</strong>
                    <span className="muted small">{s.title}{s.invited ? " · invited, first sign-in" : ""}</span>
                  </a>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </main>
  );
}
