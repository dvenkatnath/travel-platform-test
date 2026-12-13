import type { Points } from "./api";

/** Points maths, matching the loyalty service: value rounds down so points never over-pay. */
export const pointsValue = (points: number, rupeesPerPoint: number) => Math.floor(points * rupeesPerPoint + 1e-9);

export interface PointsRange {
  min: number;
  max: number;
  /** False when the customer has fewer points than the bank's minimum redemption. */
  usable: boolean;
}

/** How many points a customer may put towards a price: up to their balance and the fare's value. */
export function pointsRange(points: Points, price: number): PointsRange {
  const rate = Number(points.programme.rupeesPerPoint);
  const max = Math.min(points.available, Math.floor(price / rate + 1e-9));
  const min = points.programme.minRedeem;
  return { min, max, usable: max >= min && max > 0 };
}

export const cardAmount = (price: number, points: number, rupeesPerPoint: number) =>
  Math.max(0, price - pointsValue(points, rupeesPerPoint));
