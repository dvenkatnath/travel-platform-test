import type { Points, PointsDisplay } from "./api";
import { inr, number } from "./format";

/** Points maths, matching the loyalty service: value rounds down so points never over-pay. */
export const pointsValue = (points: number, rupeesPerPoint: number) => Math.floor(points * rupeesPerPoint + 1e-9);

export interface PointsRange {
  min: number;
  max: number;
  /** False when the customer has fewer points than the bank's minimum redemption. */
  usable: boolean;
}

/**
 * How many points a customer may put towards a price: up to their balance, and no more than it takes
 * to cover the whole fare. Because a point's value rounds down, covering the fare can need a point
 * more than price / rate (₹5,135 at ₹0.40 is 12,838 points, not 12,837 which would leave ₹1 to pay).
 */
export function pointsRange(points: Points, price: number): PointsRange {
  const rate = Number(points.programme.rupeesPerPoint);
  let cover = Math.ceil(price / rate - 1e-9);
  if (pointsValue(cover, rate) > price) cover -= 1;
  const max = Math.min(points.available, cover);
  const min = points.programme.minRedeem;
  return { min, max, usable: max >= min && max > 0 };
}

export const cardAmount = (price: number, points: number, rupeesPerPoint: number) =>
  Math.max(0, price - pointsValue(points, rupeesPerPoint));

/**
 * Points earned on a booking, using the bank's own value of a point: the earn rate gives back a
 * share of the money paid, in rupees, and that is turned into points at the bank's rate.
 * e.g. ₹6,000 at 3% = ₹180 back; at ₹0.40 a point that is 450 points.
 */
export const earnPoints = (amountPaid: number, earnPercent: number, rupeesPerPoint: number) =>
  rupeesPerPoint > 0 ? Math.floor((amountPaid * earnPercent) / 100 / rupeesPerPoint + 1e-9) : 0;

/** The most a customer's points can take off a fare: their balance's value, capped at the fare. */
export function maxOff(points: Points, price: number): number {
  const range = pointsRange(points, price);
  return range.usable ? pointsValue(range.max, Number(points.programme.rupeesPerPoint)) : 0;
}

/** The line a fare shows about points, in the style the bank chose; null when there is nothing to say. */
export function pointsLine(display: PointsDisplay | undefined, points: Points | null, price: number, pointsName: string): string | null {
  if (!points) return null;
  const rate = Number(points.programme.rupeesPerPoint);
  if (display?.mode === "EARN") {
    const earned = earnPoints(price, Number(display.earnPercent), rate);
    return earned > 0 ? `Earn ${number(earned)} ${pointsName}` : null;
  }
  const off = maxOff(points, price);
  return off > 0 ? `Up to ${inr(off)} off with ${pointsName}` : null;
}
