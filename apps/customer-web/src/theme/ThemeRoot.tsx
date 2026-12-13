import type { CSSProperties, ReactNode } from "react";
import type { Experience } from "../api";
import { cssVariables, tokensForExperience } from "./themes";

/** Pours the bank's theme into CSS variables for everything below it. */
export function ThemeRoot({ experience, children }: { experience: Experience; children: ReactNode }) {
  const tokens = tokensForExperience(experience);
  return (
    <div
      className={`app theme-${experience.branding.theme.toLowerCase()} layout-${tokens.layout}`}
      style={cssVariables(tokens) as CSSProperties}
      data-tenant={experience.tenant.id}
    >
      {children}
    </div>
  );
}
