import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { VitePWA } from "vite-plugin-pwa";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
    // Guarda os arquivos do site para ele abrir sem internet. Nunca uma resposta da API: não configurar runtimeCaching.
    VitePWA({
      filename: "sw.js",
      injectRegister: false,
      manifest: false,
      workbox: {
        globPatterns: ["index.html", "manifest.json", "favicon.svg", "icons/*.png", "assets/*.{js,css}", "assets/*-latin-wght-*.woff2"],
        navigateFallback: "/index.html",
        navigateFallbackDenylist: [/^\/api\//],
        // Uma versão nova do site vale na próxima página aberta, sem recarregar a que está em uso.
        skipWaiting: true,
        clientsClaim: true,
        cleanupOutdatedCaches: true,
        inlineWorkboxRuntime: true,
      },
    }),
  ],
  server: {
    port: 5173,
    proxy: { "/api": process.env.API_URL ?? "http://localhost:8080" },
  },
  test: {
    environment: "jsdom",
    include: ["src/**/*.test.{ts,tsx}"],
    setupFiles: "./src/test-setup.ts",
  },
});
