import { useEffect, useRef, useState } from "react";
import type { Experience } from "../api";

const PREVIEW_MESSAGE = "tp:preview";
const PREVIEW_READY = "tp:preview-ready";

export const customerAppUrl = (raw: string | undefined) => (raw ?? "http://localhost:5173").replace(/\/$/, "");

/**
 * The real customer app in a phone frame, driven by the draft settings. The app is framed with
 * ?preview=1, says when it is ready, and re-renders on every draft we post to its origin only.
 */
export function Preview({ experience, appUrl = customerAppUrl(import.meta.env.VITE_CUSTOMER_APP_URL) }: { experience: Experience; appUrl?: string }) {
  const frame = useRef<HTMLIFrameElement>(null);
  // Counts the app's ready signals, so a reloaded preview gets the draft again.
  const [ready, setReady] = useState(0);
  const origin = new URL(appUrl).origin;

  useEffect(() => {
    const onMessage = (ev: MessageEvent) => {
      if (ev.origin === origin && (ev.data as { type?: string } | null)?.type === PREVIEW_READY) setReady((n) => n + 1);
    };
    window.addEventListener("message", onMessage);
    return () => window.removeEventListener("message", onMessage);
  }, [origin]);

  useEffect(() => {
    if (ready > 0) frame.current?.contentWindow?.postMessage({ type: PREVIEW_MESSAGE, experience }, origin);
  }, [ready, experience, origin]);

  return (
    <aside className="preview" aria-label="Live preview">
      <span className="preview-label">Live preview{ready > 0 ? "" : " (loading)"}</span>
      <div className="phone">
        <iframe ref={frame} title="Customer app preview" src={`${appUrl}/?preview=1`} />
      </div>
      <span className="muted small">Sample customer. Nothing here is live until you publish.</span>
    </aside>
  );
}
