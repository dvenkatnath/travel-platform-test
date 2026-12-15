import { useCallback, useEffect, useState } from "react";
import { api, SignedOut, type ConsoleUser, type Role, type SignInPolicy } from "../api";
import { NoticeBar, Section, type Notice } from "../components/ui";
import type { PageProps } from "./types";

/** Each right, in the words a bank admin uses. */
export const RIGHTS: Array<{ id: Role; label: string; description: string }> = [
  { id: "branding", label: "Branding", description: "Theme, colours, fonts, logo, points name and home layout" },
  { id: "rules", label: "Search rules", description: "Ranking strategy, markups, promotions and guardrails" },
  { id: "suppliers", label: "Suppliers", description: "Switch suppliers on or off for the bank" },
  { id: "reports", label: "Reports", description: "Supplier and sales reports, including margins" },
  { id: "users", label: "Users", description: "Add users, change their rights, disable them, sign-in settings" },
];

const STATUS: Record<ConsoleUser["status"], { label: string; tone: string }> = {
  ACTIVE: { label: "Active", tone: "pill-green" },
  INVITED: { label: "Invited", tone: "pill-amber" },
  DISABLED: { label: "Disabled", tone: "pill-red" },
};

const lower = (roles: string[]) => roles.map((r) => r.toLowerCase() as Role);
const sameRights = (a: Role[], b: Role[]) => [...a].sort().join() === [...b].sort().join();
const when = (iso: string | null) =>
  iso ? new Date(iso).toLocaleString("en-IN", { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }) : "Never";

function RightsPicker({ value, onChange, disabled, label }: { value: Role[]; onChange: (r: Role[]) => void; disabled: boolean; label: string }) {
  return (
    <div className="rights" role="group" aria-label={label}>
      {RIGHTS.map((r) => (
        <label key={r.id} className={value.includes(r.id) ? "right on" : "right"} title={r.description}>
          <input type="checkbox" checked={value.includes(r.id)} disabled={disabled}
            onChange={(e) => onChange(e.target.checked ? [...value, r.id] : value.filter((x) => x !== r.id))} />
          {r.label}
        </label>
      ))}
    </div>
  );
}

/** Who can use this bank's console, with which rights, and how they sign in. */
export function UsersPage({ me, onSignedOut }: PageProps) {
  const [users, setUsers] = useState<ConsoleUser[] | null>(null);
  const [drafts, setDrafts] = useState<Record<string, Role[]>>({});
  const [policy, setPolicy] = useState<SignInPolicy | null>(null);
  const [policyDraft, setPolicyDraft] = useState<SignInPolicy | null>(null);
  const [invite, setInvite] = useState({ name: "", email: "", title: "", roles: ["reports"] as Role[] });
  const [notice, setNotice] = useState<Notice>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const allowed = me.roles.includes("users");

  const fail = useCallback((e: unknown) => {
    if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message });
  }, [onSignedOut]);

  const load = useCallback(() => {
    Promise.all([api.users(), api.signInPolicy()]).then(([u, p]) => {
      setUsers(u);
      setDrafts({});
      setPolicy(p);
      setPolicyDraft(p);
    }).catch(fail);
  }, [fail]);

  useEffect(() => { if (allowed) load(); }, [allowed, load]);

  if (!allowed) {
    return (
      <main className="page">
        <h1>Users and rights</h1>
        <p className="notice notice-info" role="note">Only people with the Users right can see who has console access. Ask your bank’s console admin.</p>
      </main>
    );
  }

  const run = async (key: string, action: () => Promise<unknown>, ok: string): Promise<boolean> => {
    setBusy(key);
    setNotice(null);
    try {
      await action();
      setNotice({ kind: "ok", text: ok });
      load();
      return true;
    } catch (e) {
      fail(e);
      return false;
    } finally {
      setBusy(null);
    }
  };

  const save = (u: ConsoleUser) => run(u.id, () => api.updateUser(u.id, { roles: drafts[u.id]!, status: u.status, title: u.title }),
    `${u.name}'s rights are updated. They apply straight away.`);
  const setStatus = (u: ConsoleUser, status: ConsoleUser["status"]) =>
    run(u.id, () => api.updateUser(u.id, { roles: drafts[u.id] ?? lower(u.roles), status, title: u.title }),
      status === "DISABLED" ? `${u.name} can no longer sign in or change anything.` : `${u.name} can sign in again.`);
  const emailOk = /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(invite.email.trim())
    && (!policy?.emailDomain || invite.email.trim().toLowerCase().endsWith(`@${policy.emailDomain}`));
  const policyDirty = policy && policyDraft && JSON.stringify(policy) !== JSON.stringify(policyDraft);
  const counts = { active: (users ?? []).filter((u) => u.status === "ACTIVE").length, invited: (users ?? []).filter((u) => u.status === "INVITED").length };

  return (
    <main className="page">
      <div className="page-head">
        <div>
          <h1>Users and rights</h1>
          <p className="muted">Who can use {me.tenantName}’s console and what each person may change. People sign in with their {me.tenantName} work account; changes here apply straight away.</p>
        </div>
        {users && <span className="muted small">{counts.active} active · {counts.invited} invited</span>}
      </div>
      <NoticeBar notice={notice} />

      <table className="table users-table">
        <thead>
          <tr><th scope="col">Person</th><th scope="col">Rights</th><th scope="col">Status</th><th scope="col">Last sign-in</th><th scope="col"><span className="sr-only">Actions</span></th></tr>
        </thead>
        <tbody>
          {users === null && !notice && <tr><td colSpan={5} aria-busy="true">Loading…</td></tr>}
          {(users ?? []).map((u) => {
            const current = drafts[u.id] ?? lower(u.roles);
            const dirty = !sameRights(current, lower(u.roles));
            const self = !me.platform && u.id === me.staffId;
            return (
              <tr key={u.id} data-user={u.id} className={u.status === "DISABLED" ? "row-off" : undefined}>
                <th scope="row">
                  <strong>{u.name}</strong>{self && <span className="pill pill-strong you">You</span>}
                  <span className="muted small block">{u.email}</span>
                  {u.title && <span className="muted small block">{u.title}</span>}
                </th>
                <td>
                  <RightsPicker label={`Rights for ${u.name}`} value={current} disabled={busy !== null || u.status === "DISABLED"}
                    onChange={(r) => setDrafts({ ...drafts, [u.id]: r })} />
                  {current.length === 0 && <span className="muted small block">Read only</span>}
                </td>
                <td><span className={`pill ${STATUS[u.status].tone}`}>{STATUS[u.status].label}</span></td>
                <td className="small">{when(u.lastSignInAt)}</td>
                <td>
                  <div className="actions">
                    {dirty && <button type="button" className="btn btn-primary btn-small" disabled={busy !== null} onClick={() => save(u)}>Save rights</button>}
                    {u.status === "DISABLED"
                      ? <button type="button" className="btn btn-secondary btn-small" disabled={busy !== null} onClick={() => setStatus(u, "ACTIVE")}>Enable</button>
                      : !self && <button type="button" className="btn btn-secondary btn-small" disabled={busy !== null} onClick={() => setStatus(u, "DISABLED")}>Disable</button>}
                  </div>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>

      <div className="split">
        <div className="stack">
          <Section title="Add a user">
            <div className="form-grid">
              <label className="field">Full name
                <input value={invite.name} maxLength={80} onChange={(e) => setInvite({ ...invite, name: e.target.value })} />
              </label>
              <label className="field">Work email
                <input type="email" value={invite.email} placeholder={policy?.emailDomain ? `name@${policy.emailDomain}` : "name@bank.example"}
                  onChange={(e) => setInvite({ ...invite, email: e.target.value })} />
              </label>
              <label className="field">Job title (optional)
                <input value={invite.title} maxLength={80} onChange={(e) => setInvite({ ...invite, title: e.target.value })} />
              </label>
            </div>
            <RightsPicker label="Rights for the new user" value={invite.roles} disabled={busy !== null} onChange={(roles) => setInvite({ ...invite, roles })} />
            {invite.email.trim() && !emailOk && (
              <p className="notice notice-error" role="alert">Use a work email{policy?.emailDomain ? ` at @${policy.emailDomain}` : ""}.</p>
            )}
            <div className="actions">
              <button type="button" className="btn btn-primary" disabled={busy !== null || !invite.name.trim() || !emailOk}
                onClick={() => run("invite", () => api.inviteUser({ ...invite, name: invite.name.trim(), email: invite.email.trim(), title: invite.title.trim() }),
                  `${invite.name.trim()} is invited. They become active the first time they sign in.`).then((done) => done && setInvite({ name: "", email: "", title: "", roles: ["reports"] }))}>
                Add user
              </button>
              <span className="muted small">They sign in with their work account; no password is created here.</span>
            </div>
          </Section>
        </div>

        <Section title="Sign-in settings">
          {policyDraft && (
            <>
              <label className="field">Sign in again after
                <select value={policyDraft.sessionHours} aria-label="Session length"
                  onChange={(e) => setPolicyDraft({ ...policyDraft, sessionHours: Number(e.target.value) })}>
                  {[1, 2, 4, 8, 12].map((h) => <option key={h} value={h}>{h} {h === 1 ? "hour" : "hours"}</option>)}
                </select>
              </label>
              <label className="check">
                <input type="checkbox" checked={policyDraft.mfaRequired} onChange={(e) => setPolicyDraft({ ...policyDraft, mfaRequired: e.target.checked })} />
                Require multi-factor sign-in at {me.tenantName}’s identity provider
              </label>
              <label className="field">Allowed work email domain
                <input value={policyDraft.emailDomain ?? ""} placeholder="Any domain"
                  onChange={(e) => setPolicyDraft({ ...policyDraft, emailDomain: e.target.value.trim() || null })} />
              </label>
              <div className="actions">
                <button type="button" className="btn btn-primary" disabled={!policyDirty || busy !== null}
                  onClick={() => run("policy", () => api.saveSignInPolicy(policyDraft), "Sign-in settings saved. New sessions use them.")}>
                  Save settings
                </button>
              </div>
            </>
          )}
        </Section>
      </div>

      <Section title="What each right allows">
        <dl className="kv">
          {RIGHTS.map((r) => [<dt key={`${r.id}-t`}>{r.label}</dt>, <dd key={`${r.id}-d`} className="muted">{r.description}</dd>])}
          <dt>No rights</dt><dd className="muted">Can look at every page but change nothing</dd>
        </dl>
      </Section>
    </main>
  );
}
