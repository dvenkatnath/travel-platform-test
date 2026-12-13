import type { Experience, ThemeName } from "../api";
import { onColor, tint } from "./color";

/**
 * Design tokens for the three approved themes (UI/UX canvas, Main artboard). A theme decides
 * layout and feel; the bank's brand colours are poured in. Every token becomes a CSS custom
 * property, so components never branch on the theme name except for layout choices.
 */
export interface Tokens {
  layout: "cards" | "rows" | "tiles";
  pageBg: string; cardBg: string; ink: string; muted: string; line: string; dash: string; soft: string;
  hl: string; good: string; goodBg: string; warn: string; warnBg: string;
  radius: string; innerRadius: string; btnRadius: string; chipRadius: string; sheetRadius: string;
  font: string; headFont: string; headWeight: string;
  headerBg: string; headerFg: string; headerLine: string;
  pillBg: string; pillFg: string; pillBorder: string;
  greet: string; greetSize: string; greetWeight: string; greetTrack: string; codeSize: string; titleSize: string; titleWeight: string;
  shadow: string; cardBorder: string;
  searchBg: string; searchFg: string; searchLine: string; searchBorder: string;
  searchBtnBg: string; searchBtnFg: string; btnBg: string; btnFg: string;
  balBg: string; balFg: string; balNum: string; balBorder: string;
  eyebrowCase: string; eyebrowTrack: string; sheetBg: string; skel: string;
  tabOnBg: string; tabOnFg: string; tabOnBorder: string; tabOffBg: string; tabOffFg: string; tabOffBorder: string;
}

const stack = (font: string) => {
  const serif = ["Instrument Serif", "DM Serif Display", "Playfair Display", "Lora"].includes(font);
  return `"${font}", ${serif ? "Georgia, serif" : "system-ui, sans-serif"}`;
};

export function tokensFor(theme: ThemeName, primary: string, accent: string, headingFont: string, bodyFont: string): Tokens {
  const onP = onColor(primary);
  const onA = onColor(accent);
  const soft = tint(primary);
  const pLight = onP === "#FFFFFF";
  const fonts = { font: stack(bodyFont), headFont: stack(headingFont) };
  switch (theme) {
    case "CLASSIC":
      return {
        layout: "cards", pageBg: "#F3F5F8", cardBg: "#FFFFFF", ink: "#10151C", muted: "#566170", line: "#E1E5EB", dash: "#C3CAD4",
        soft, hl: primary, good: "#0A7A4B", goodBg: "#E6F4EC", warn: "#A8500A", warnBg: "#FCEFDD",
        radius: "14px", innerRadius: "10px", btnRadius: "12px", chipRadius: "999px", sheetRadius: "20px 20px 0 0",
        ...fonts, headWeight: "700", headerBg: primary, headerFg: onP, headerLine: "0",
        pillBg: pLight ? "rgba(255,255,255,.16)" : "rgba(0,0,0,.1)", pillFg: onP, pillBorder: "0",
        greet: "Where to next?", greetSize: "26px", greetWeight: "700", greetTrack: "-.01em", codeSize: "28px", titleSize: "16px", titleWeight: "700",
        shadow: "0 1px 2px rgba(16,21,28,.06), 0 6px 16px rgba(16,21,28,.05)", cardBorder: "1px solid #E1E5EB",
        searchBg: "#FFFFFF", searchFg: "#10151C", searchLine: "#C3CAD4", searchBorder: "1px solid #E1E5EB",
        searchBtnBg: primary, searchBtnFg: onP, btnBg: primary, btnFg: onP,
        balBg: primary, balFg: onP, balNum: onP, balBorder: "0", eyebrowCase: "none", eyebrowTrack: "0",
        sheetBg: "#FFFFFF", skel: "#E1E5EB",
        tabOnBg: primary, tabOnFg: onP, tabOnBorder: "0", tabOffBg: "#FFFFFF", tabOffFg: "#10151C", tabOffBorder: "1px solid #E1E5EB",
      };
    case "PREMIUM":
      return {
        layout: "rows", pageBg: "#0B0D11", cardBg: "#14171D", ink: "#F4F1EA", muted: "#A7ACB6", line: "#2A2F39", dash: "#434A57",
        soft: "#1C2028", hl: accent, good: "#7ADBA9", goodBg: "#14251E", warn: "#F3B56B", warnBg: "#2A2116",
        radius: "6px", innerRadius: "4px", btnRadius: "4px", chipRadius: "4px", sheetRadius: "10px 10px 0 0",
        ...fonts, headWeight: "400", headerBg: "#0B0D11", headerFg: "#F4F1EA", headerLine: "1px solid #2A2F39",
        pillBg: "transparent", pillFg: accent, pillBorder: "1px solid #434A57",
        greet: "Your next journey, considered.", greetSize: "38px", greetWeight: "400", greetTrack: "-.01em", codeSize: "34px", titleSize: "21px", titleWeight: "400",
        shadow: "none", cardBorder: "1px solid #2A2F39",
        searchBg: "#14171D", searchFg: "#F4F1EA", searchLine: "#434A57", searchBorder: "1px solid #2A2F39",
        searchBtnBg: accent, searchBtnFg: onA, btnBg: accent, btnFg: onA,
        balBg: "#14171D", balFg: "#F4F1EA", balNum: accent, balBorder: `1px solid ${accent}`, eyebrowCase: "uppercase", eyebrowTrack: ".1em",
        sheetBg: "#14171D", skel: "#1C2028",
        tabOnBg: "#1C2028", tabOnFg: accent, tabOnBorder: `1px solid ${accent}`, tabOffBg: "transparent", tabOffFg: "#A7ACB6", tabOffBorder: "1px solid #2A2F39",
      };
    case "VIVID":
      return {
        layout: "tiles", pageBg: "#FFFFFF", cardBg: "#FFFFFF", ink: "#0F1217", muted: "#555C67", line: "#E6E8EE", dash: "#C5CAD3",
        soft, hl: primary, good: "#0A7A4B", goodBg: "#E6F4EC", warn: "#A8500A", warnBg: "#FCEFDD",
        radius: "26px", innerRadius: "18px", btnRadius: "999px", chipRadius: "999px", sheetRadius: "30px 30px 0 0",
        ...fonts, headWeight: "800", headerBg: "#FFFFFF", headerFg: "#0F1217", headerLine: "0",
        pillBg: soft, pillFg: primary, pillBorder: "0",
        greet: "Let’s go somewhere!", greetSize: "38px", greetWeight: "800", greetTrack: "-.02em", codeSize: "30px", titleSize: "17px", titleWeight: "800",
        shadow: "none", cardBorder: "1.5px solid #E6E8EE",
        searchBg: primary, searchFg: onP, searchLine: pLight ? "rgba(255,255,255,.45)" : "rgba(0,0,0,.35)", searchBorder: "0",
        searchBtnBg: onP, searchBtnFg: primary, btnBg: primary, btnFg: onP,
        balBg: soft, balFg: "#0F1217", balNum: primary, balBorder: "0", eyebrowCase: "none", eyebrowTrack: "0",
        sheetBg: "#FFFFFF", skel: soft,
        tabOnBg: primary, tabOnFg: onP, tabOnBorder: "0", tabOffBg: soft, tabOffFg: "#0F1217", tabOffBorder: "0",
      };
  }
}

export const tokensForExperience = (e: Experience) =>
  tokensFor(e.branding.theme, e.branding.primaryColor, e.branding.accentColor, e.branding.effectiveFonts.heading, e.branding.effectiveFonts.body);

/** Tokens as CSS custom properties: `pageBg` becomes `--page-bg`. */
export function cssVariables(tokens: Tokens): Record<string, string> {
  const vars: Record<string, string> = {};
  for (const [key, value] of Object.entries(tokens)) {
    if (key === "layout" || key === "greet") continue;
    vars[`--${key.replace(/[A-Z]/g, (c) => `-${c.toLowerCase()}`)}`] = value;
  }
  return vars;
}
