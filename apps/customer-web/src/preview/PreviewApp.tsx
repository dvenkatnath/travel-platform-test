import { useEffect, useState } from "react";
import type { Customer, Experience, Points } from "../api";
import { defaultSearch } from "../App";
import { Home } from "../screens/Home";
import { ThemeRoot } from "../theme/ThemeRoot";
import { PREVIEW_READY, parsePreview } from "./protocol";

const SAMPLE_CUSTOMER: Customer = {
  tenant: "preview", firstName: "Asha", segment: "STANDARD", pointsBalance: 24000, eligibleFareTypes: [], profile: {},
};

const samplePoints = (e: Experience): Points => ({
  available: 24000, value: "12000.00",
  programme: { pointsName: e.branding.pointsName, rupeesPerPoint: "0.50", minRedeem: 500 },
});

/** Home screen driven by the console's draft settings. See ./protocol.ts. */
export function PreviewApp({ origins, target = window.parent }: { origins: string[]; target?: Window }) {
  const [experience, setExperience] = useState<Experience | null>(null);

  useEffect(() => {
    const onMessage = (ev: MessageEvent) => {
      if (!origins.includes(ev.origin)) return;
      const next = parsePreview(ev.data);
      if (next) setExperience(next);
    };
    window.addEventListener("message", onMessage);
    for (const origin of origins) target.postMessage({ type: PREVIEW_READY }, origin);
    return () => window.removeEventListener("message", onMessage);
  }, [origins, target]);

  if (!experience) return <div className="boot" aria-busy="true" />;
  return (
    <ThemeRoot experience={experience}>
      <Home experience={experience} customer={SAMPLE_CUSTOMER} search={defaultSearch()} onSearchChange={() => {}} onSubmit={() => {}}
        points={samplePoints(experience)} trips={[]} />
    </ThemeRoot>
  );
}
