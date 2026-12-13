import type { ComponentType } from "react";
import type { WidgetType } from "../api";
import type { WidgetProps } from "./context";
import { Balance } from "./Balance";
import { Greet } from "./Greet";
import { Offer } from "./Offer";
import { SearchWidget } from "./SearchWidget";
import { Tabs } from "./Tabs";
import { Trips } from "./Trips";
import { Trust } from "./Trust";

/**
 * Widget registry: the server-driven layout (tenant config service) names widgets; this maps
 * names to components. A name the app does not know is skipped, so a newer layout never breaks
 * an older app build (see ADR 0007).
 */
export const WIDGETS: Record<WidgetType, ComponentType<WidgetProps>> = {
  GREET: Greet,
  TABS: Tabs,
  SEARCH: SearchWidget,
  BALANCE: Balance,
  OFFER: Offer,
  TRIPS: Trips,
  TRUST: Trust,
};

export function widgetFor(name: string): ComponentType<WidgetProps> | null {
  return (WIDGETS as Record<string, ComponentType<WidgetProps>>)[name] ?? null;
}
