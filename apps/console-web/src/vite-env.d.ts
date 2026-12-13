/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Where the customer app runs; framed with ?preview=1 for the live preview. */
  readonly VITE_CUSTOMER_APP_URL?: string;
}
