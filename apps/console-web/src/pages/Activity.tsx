import { useEffect, useState } from "react";
import { api, SignedOut, type AuditEntry } from "../api";
import { NoticeBar, type Notice } from "../components/ui";
import type { PageProps } from "./types";

const OUTCOME: Record<AuditEntry["outcome"], { label: string; tone: string }> = {
  ok: { label: "Done", tone: "pill-green" },
  rejected: { label: "Refused", tone: "pill-amber" },
  failed: { label: "Failed", tone: "pill-red" },
};

/** Who changed what at this bank, newest first. The log pipeline keeps the durable copy. */
export function Activity({ me, onSignedOut }: PageProps) {
  const [rows, setRows] = useState<AuditEntry[] | null>(null);
  const [notice, setNotice] = useState<Notice>(null);
  useEffect(() => {
    api.audit().then(setRows).catch((e: unknown) => {
      if (e instanceof SignedOut) onSignedOut(); else setNotice({ kind: "error", text: (e as Error).message });
    });
  }, [onSignedOut]);

  return (
    <main className="page">
      <div className="page-head">
        <div>
          <h1>Recent changes</h1>
          <p className="muted">Every change made in the console at {me.tenantName}, including refused ones.</p>
        </div>
      </div>
      <NoticeBar notice={notice} />
      <table className="table">
        <thead><tr><th scope="col">When</th><th scope="col">Who</th><th scope="col">What</th><th scope="col">Outcome</th></tr></thead>
        <tbody>
          {rows !== null && rows.length === 0 && <tr><td colSpan={4} className="muted">No changes since the console started.</td></tr>}
          {(rows ?? []).map((r, i) => (
            <tr key={`${r.at}-${i}`}>
              <td className="small">{new Date(r.at).toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "medium" })}</td>
              <td>{r.staffName}</td>
              <td><strong>{r.action}</strong><span className="muted small block">{r.detail}</span></td>
              <td><span className={`pill ${OUTCOME[r.outcome].tone}`}>{OUTCOME[r.outcome].label}</span></td>
            </tr>
          ))}
        </tbody>
      </table>
    </main>
  );
}
