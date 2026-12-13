import { describe, expect, it } from "vitest";
import { luminance, onColor, tint } from "../theme/color";
import { cssVariables, tokensFor } from "../theme/themes";

const contrast = (a: string, b: string) => {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi! + 0.05) / (lo! + 0.05);
};

describe("themes", () => {
  it("keeps button text readable for every demo brand", () => {
    const brands = [["#1E3A8A", "#D4B57A"], ["#0F6B53", "#7FD1B0"], ["#B4441C", "#F2A65A"]] as const;
    for (const [p, a] of brands)
      for (const theme of ["CLASSIC", "PREMIUM", "VIVID"] as const) {
        const t = tokensFor(theme, p, a, "Figtree", "Figtree");
        expect(contrast(t.btnBg, t.btnFg), `${theme} ${p}`).toBeGreaterThanOrEqual(4.5);
        expect(contrast(t.searchBtnBg, t.searchBtnFg), `${theme} ${p} search`).toBeGreaterThanOrEqual(4.5);
      }
  });

  it("gives each theme its own layout and feel, not just colours", () => {
    const [c, p, v] = (["CLASSIC", "PREMIUM", "VIVID"] as const).map((th) => tokensFor(th, "#1E3A8A", "#D4B57A", "Figtree", "Figtree"));
    expect(new Set([c!.layout, p!.layout, v!.layout]).size).toBe(3);
    expect(new Set([c!.radius, p!.radius, v!.radius]).size).toBe(3);
    expect(p!.pageBg).toBe("#0B0D11");
  });

  it("uses serif fallbacks for serif heading fonts", () => {
    expect(tokensFor("PREMIUM", "#1E3A8A", "#D4B57A", "Instrument Serif", "DM Sans").headFont).toContain("Georgia");
    expect(tokensFor("CLASSIC", "#1E3A8A", "#D4B57A", "Figtree", "Figtree").headFont).toContain("sans-serif");
  });

  it("exposes tokens as kebab-case CSS variables", () => {
    const vars = cssVariables(tokensFor("CLASSIC", "#0F6B53", "#7FD1B0", "Figtree", "Figtree"));
    expect(vars["--page-bg"]).toBe("#F3F5F8");
    expect(vars["--btn-bg"]).toBe("#0F6B53");
    expect(vars).not.toHaveProperty("--layout");
  });

  it("picks dark ink on light colours and white on dark", () => {
    expect(onColor("#F2A65A")).toBe("#10151C");
    expect(onColor("#1E3A8A")).toBe("#FFFFFF");
    expect(tint("#000000", 0.1)).toBe("#E6E6E6");
  });
});
