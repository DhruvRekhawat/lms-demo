import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

// In development the dashboard calls the API through /api, proxied to the Fastify server.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      "/api": {
        target: process.env.API_URL ?? "http://127.0.0.1:8080",
        rewrite: (path) => path.replace(/^\/api/, ""),
      },
    },
  },
});
