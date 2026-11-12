import { defineConfig } from "@playwright/test";

// Prérequis : backend (port 8080, profil local) et frontend (port 3000) lancés sur une base de démo neuve.
// En local, le Chrome installé est utilisé ; dans la CI, le Chromium de Playwright.
export default defineConfig({
  testDir: "tests",
  workers: 1,
  fullyParallel: false,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["list"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: "http://localhost:3000",
    channel: process.env.CI ? undefined : "chrome",
    locale: "fr-FR",
    timezoneId: "Europe/Paris",
    viewport: { width: 1440, height: 900 },
    screenshot: "only-on-failure",
    trace: "retain-on-failure",
  },
});
