import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

// In development the console BFF runs on :8091; the console calls it on the same origin through
// this proxy, so the staff cookie stays first-party and SameSite=Strict.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5174,
    proxy: { "/api": "http://localhost:8091", "/auth": "http://localhost:8091" },
  },
  test: {
    environment: "jsdom",
  },
});
