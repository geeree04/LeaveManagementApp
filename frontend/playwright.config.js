import { defineConfig } from '@playwright/test'

// End-to-end tests run a real browser against the running Docker stack:
//   docker compose up -d --wait   then   npm run e2e   (from frontend/)
// The browser: by default Playwright's own Chromium (once: npx playwright install chromium).
// To use a browser that is already installed instead, set PW_CHANNEL, e.g. PW_CHANNEL=msedge or chrome.
export default defineConfig({
  testDir: './e2e',
  workers: 1,
  timeout: 30_000,
  reporter: [['list']],
  use: {
    baseURL: process.env.BASE_URL || 'http://localhost:8080',
    channel: process.env.PW_CHANNEL || 'chromium',
    headless: true,
    viewport: { width: 1280, height: 800 },
    trace: 'off',
    locale: 'en-GB',
    timezoneId: 'Indian/Mauritius',
  },
})
