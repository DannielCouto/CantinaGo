import { defineConfig, devices } from '@playwright/test'

/**
 * E2E tests of the web UI against a running stack (SCRUM-1135, Quality Manual 5.3).
 * Start it first with `docker compose up -d --build --wait`; E2E_BASE_URL points elsewhere.
 */
export default defineConfig({
  testDir: './tests',
  // The flows share one database (the seeded demo accounts and fleet), so they run one at a time.
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  timeout: 60_000,
  expect: { timeout: 10_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost',
    locale: 'pt-PT',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
})
