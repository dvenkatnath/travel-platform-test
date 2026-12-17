import { buildApp } from "./app.ts";
import { loadConfig } from "./config.ts";

const config = loadConfig();
const app = buildApp({ config, fetch: globalThis.fetch, now: () => Date.now() });
await app.listen({ port: config.port, host: process.env.HOST ?? "0.0.0.0" });
console.log(`console-bff listening on :${config.port}${config.mockIdp ? " (mock staff sign-in enabled)" : ""}`);
