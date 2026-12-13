/**
 * Runtime configuration from the environment. Demo defaults match the local stack; every
 * secret must be overridden outside local development.
 */
export interface Config {
  port: number;
  tenantConfigUrl: string;
  srpUrl: string;
  bookingUrl: string;
  loyaltyUrl: string;
  /** Signs the session cookie. */
  sessionSecret: string;
  /** Per-bank secret the bank (here: the mock IdP) signs its hand-off token with. */
  bankSecrets: Record<string, string>;
  /** Where to send the browser after a successful hand-off. */
  appUrl: string;
  /** Enables the mock bank login pages used for demos. */
  mockIdp: boolean;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const local = "local-only-change-me";
  return {
    port: Number(env.PORT ?? 8090),
    tenantConfigUrl: env.TENANT_CONFIG_URL ?? "http://localhost:8081",
    srpUrl: env.SRP_URL ?? "http://localhost:8083",
    bookingUrl: env.BOOKING_URL ?? "http://localhost:8084",
    loyaltyUrl: env.LOYALTY_URL ?? "http://localhost:8086",
    sessionSecret: env.SESSION_SECRET ?? local,
    bankSecrets: {
      aurora: env.AURORA_SSO_SECRET ?? `${local}-aurora`,
      meridian: env.MERIDIAN_SSO_SECRET ?? `${local}-meridian`,
      saffron: env.SAFFRON_SSO_SECRET ?? `${local}-saffron`,
    },
    appUrl: env.APP_URL ?? "/",
    mockIdp: (env.MOCK_IDP ?? "true") === "true",
  };
}
