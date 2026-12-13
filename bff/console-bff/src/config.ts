/**
 * Runtime configuration from the environment. Demo defaults match the local stack; every
 * secret must be overridden outside local development.
 */
export interface Config {
  port: number;
  tenantConfigUrl: string;
  srpUrl: string;
  supplierGatewayUrl: string;
  /** Signs the staff session cookie. */
  sessionSecret: string;
  /** Where to send the browser after sign-in. */
  appUrl: string;
  /** Enables the mock bank staff sign-in used for demos. Real banks sign staff in through their workforce IdP. */
  mockIdp: boolean;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  return {
    port: Number(env.PORT ?? 8091),
    tenantConfigUrl: env.TENANT_CONFIG_URL ?? "http://localhost:8081",
    srpUrl: env.SRP_URL ?? "http://localhost:8083",
    supplierGatewayUrl: env.SUPPLIER_GATEWAY_URL ?? "http://localhost:8082",
    sessionSecret: env.SESSION_SECRET ?? "local-only-change-me-console",
    appUrl: env.APP_URL ?? "/",
    mockIdp: (env.MOCK_IDP ?? "true") === "true",
  };
}
