/** WCAG relative luminance of a #RRGGBB colour. */
export function luminance(hex: string): number {
  const h = hex.replace("#", "");
  if (h.length !== 6) return 0;
  const [r, g, b] = [0, 2, 4].map((i) => {
    const v = parseInt(h.slice(i, i + 2), 16) / 255;
    return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
  });
  return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!;
}

/** Ink that stays readable on the given background: near-black on light colours, white on dark. */
export const onColor = (hex: string) => (luminance(hex) > 0.4 ? "#10151C" : "#FFFFFF");

/** A pale tint of the brand colour for selected states and soft panels (about 10% colour on white). */
export function tint(hex: string, amount = 0.1): string {
  const h = hex.replace("#", "");
  const mix = (i: number) => {
    const c = parseInt(h.slice(i, i + 2), 16);
    return Math.round(255 - (255 - c) * amount).toString(16).padStart(2, "0");
  };
  return `#${mix(0)}${mix(2)}${mix(4)}`.toUpperCase();
}
