import { defineConfig } from '@playwright/test'

// End-to-end tests run a real browser against the running Docker stack:
//   docker compose up -d --wait   then   npm run e2e   (from frontend/)
// They use the Microsoft Edge already installed on Windows, so no browser download is needed.
export default defineConfig({
  testDir: './e2e',
  workers: 1,
  timeout: 30_000,
  reporter: [['list']],
  use: {
    baseURL: process.env.BASE_URL || 'http://localhost:8080',
    channel: process.env.PW_CHANNEL || 'msedge',
    headless: true,
    viewport: { width: 1280, height: 800 },
    trace: 'off',
    locale: 'en-GB', // dd/mm/yyyy date inputs, as used in Mauritius
    timezoneId: 'Indian/Mauritius',
  },
})
