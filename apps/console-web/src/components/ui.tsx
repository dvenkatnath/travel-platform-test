import type { ReactNode } from "react";

export function Section({ title, children, aside }: { title: string; children: ReactNode; aside?: ReactNode }) {
  return (
    <section className="card">
      <div className="card-head">
        <h2>{title}</h2>
        {aside}
      </div>
      {children}
    </section>
  );
}

export type Notice = { kind: "ok" | "error"; text: string } | null;

export function NoticeBar({ notice }: { notice: Notice }) {
  if (!notice) return null;
  return <p className={`notice notice-${notice.kind}`} role={notice.kind === "error" ? "alert" : "status"}>{notice.text}</p>;
}

export function ReadOnly({ role }: { role: string }) {
  return <p className="notice notice-info" role="note">Your role can view {role} but not change it.</p>;
}

export const inr = (amount: string | number | null | undefined) =>
  amount === null || amount === undefined ? "–" : `₹${new Intl.NumberFormat("en-IN").format(Math.round(Number(amount)))}`;
