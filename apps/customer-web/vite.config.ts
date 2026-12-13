import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";

// In development the BFF runs on :8090; the app calls it on the same origin through this proxy,
// so the session cookie stays first-party, as it will be when the bank app opens the web view.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: { "/api": "http://localhost:8090", "/sso": "http://localhost:8090" },
  },
  test: {
    environment: "jsdom",
  },
});
