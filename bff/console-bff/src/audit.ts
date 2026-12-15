import type { StaffSession } from "./staff.ts";

/** One change made through the console. */
export interface AuditEntry {
  at: string;
  tenant: string;
  staffId: string;
  staffName: string;
  action: string;
  detail: string;
  outcome: "ok" | "rejected" | "failed";
}

/**
 * Who changed what, per bank. Every write is also logged as a JSON line for the log pipeline,
 * which is the durable record; the in-memory copy feeds the console's "Recent changes" panel.
 */
export class AuditLog {
  private readonly byTenant = new Map<string, AuditEntry[]>();

  private readonly now: () => number;
  private readonly sink: (line: string) => void;
  private readonly keep: number;

  constructor(now: () => number, sink: (line: string) => void = (line) => console.log(line), keep = 50) {
    this.now = now;
    this.sink = sink;
    this.keep = keep;
  }

  record(staff: StaffSession, action: string, detail: string, outcome: AuditEntry["outcome"]): AuditEntry {
    const entry: AuditEntry = {
      at: new Date(this.now()).toISOString(), tenant: staff.tenant, staffId: staff.staffId,
      // A bank can always tell its own staff's changes from the platform team's.
      staffName: staff.platform ? `${staff.name} (platform team)` : staff.name,
      action, detail, outcome,
    };
    const list = this.byTenant.get(staff.tenant) ?? [];
    list.unshift(entry);
    list.length = Math.min(list.length, this.keep);
    this.byTenant.set(staff.tenant, list);
    this.sink(JSON.stringify({ type: "console.audit", ...entry }));
    return entry;
  }

  recent(tenant: string): AuditEntry[] {
    return [...(this.byTenant.get(tenant) ?? [])];
  }
}
