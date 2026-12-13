import type { Me } from "../api";

export interface PageProps {
  me: Me;
  onSignedOut: () => void;
}
