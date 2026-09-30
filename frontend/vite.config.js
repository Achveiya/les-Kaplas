import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  server: {
    port: 3000,
    // Les appels /api sont relayés au backend Spring Boot : pas de problème de CORS en dev.
    proxy: {
      "/api": process.env.VITE_BACKEND_URL || "http://localhost:8080",
    },
  },
});
