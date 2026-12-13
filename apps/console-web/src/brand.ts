import type { Branding, Experience, LayoutVersion, ThemeName, WidgetType } from "./api";

/** The three approved themes, as staff see them. Defaults mirror the tenant config service. */
export const THEMES: Array<{
  id: ThemeName; name: string; description: string; heading: string; body: string; preset: WidgetType[];
  thumb: { bg: string; card: string; line: string; radius: string; dark: boolean };
}> = [
  {
    id: "PREMIUM", name: "Premium", heading: "Instrument Serif", body: "DM Sans",
    description: "Dark and quiet, serif headings, results as elegant list rows. Suits premium and private banking.",
    preset: ["GREET", "SEARCH", "BALANCE", "TRUST", "OFFER"],
    thumb: { bg: "#0E1014", card: "#171A20", line: "1px solid #2B2F37", radius: "2px", dark: true },
  },
  {
    id: "CLASSIC", name: "Classic", heading: "Figtree", body: "Figtree",
    description: "Light cards under a solid brand header. Familiar and clear for broad retail customers.",
    preset: ["TABS", "SEARCH", "BALANCE", "OFFER", "TRIPS"],
    thumb: { bg: "#F3F4F6", card: "#FFFFFF", line: "0", radius: "6px", dark: false },
  },
  {
    id: "VIVID", name: "Vivid", heading: "Bricolage Grotesque", body: "Plus Jakarta Sans",
    description: "Bold type, rounded pills, price tiles. Energetic, for younger and digital-first customers.",
    preset: ["GREET", "TABS", "SEARCH", "OFFER", "TRIPS"],
    thumb: { bg: "#FFFFFF", card: "#FFFFFF", line: "1.5px solid #E7E9EE", radius: "999px", dark: false },
  },
];

export const themeById = (id: ThemeName) => THEMES.find((t) => t.id === id)!;

export const WIDGETS: Record<WidgetType, { name: string; description: string }> = {
  GREET: { name: "Greeting", description: "Headline in the theme font, with the customer's first name" },
  TABS: { name: "Travel tabs", description: "Flights now; hotels, trains and buses later" },
  SEARCH: { name: "Search box", description: "Flight search, always on" },
  BALANCE: { name: "Points balance", description: "Balance and its value in rupees" },
  OFFER: { name: "Bank offer", description: "Card or points promotion" },
  TRIPS: { name: "Upcoming trip", description: "Next booking at a glance" },
  TRUST: { name: "Trust strip", description: "All-in prices, refunds, support" },
};

export const ALL_WIDGETS = Object.keys(WIDGETS) as WidgetType[];

export const PRIMARY_SWATCHES = [
  { hex: "#1E3A8A", label: "Navy" }, { hex: "#0F6B53", label: "Forest green" },
  { hex: "#B4441C", label: "Saffron red" }, { hex: "#5B2A86", label: "Plum" },
];

export const ACCENT_SWATCHES = [
  { hex: "#D4B57A", label: "Gold" }, { hex: "#7FD1B0", label: "Mint" },
  { hex: "#F2A65A", label: "Amber" }, { hex: "#C4B5FD", label: "Lavender" },
];

/** Fonts the customer app ships with (kept in step with the tenant config service's list). */
export const HEADING_FONTS = ["DM Serif Display", "Playfair Display", "Lora", "Instrument Serif", "Bricolage Grotesque", "Figtree", "Inter", "Plus Jakarta Sans", "Poppins", "Mukta"];
export const BODY_FONTS = ["Inter", "DM Sans", "Figtree", "Plus Jakarta Sans", "Poppins", "Mukta", "Lora"];

export const fontStack = (font: string) => {
  const serif = ["DM Serif Display", "Playfair Display", "Lora", "Instrument Serif"].includes(font);
  return `"${font}", ${serif ? "Georgia, serif" : "system-ui, sans-serif"}`;
};

export const HEX = /^#[0-9A-Fa-f]{6}$/;

/** WCAG contrast of white text on a colour; the platform requires 4.5 for the primary colour. */
export function contrastWithWhite(hex: string): number {
  if (!HEX.test(hex)) return 0;
  const channel = (i: number) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255;
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  };
  const l = 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5);
  return 1.05 / (l + 0.05);
}

export const MIN_PRIMARY_CONTRAST = 4.5;

/** What the live preview renders: the saved experience with the draft applied on top. */
export function previewExperience(base: Experience, branding: Branding, widgets?: WidgetType[]): Experience {
  const theme = themeById(branding.theme);
  const layout: LayoutVersion = widgets ? { ...base.layout, widgets } : base.layout;
  return {
    ...base,
    branding: {
      ...branding,
      effectiveFonts: { heading: branding.headingFont ?? theme.heading, body: branding.bodyFont ?? theme.body },
    },
    layout,
  };
}
