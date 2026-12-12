import { defineConfig, devices } from '@playwright/test'

const PORT = Number(process.env.HELP_PORT ?? 3101)

/**
 * `pnpm help:screenshots`: takes the pictures of the help (public/help/<language>/) from a production build with invented
 * data (e2e/support/mock-api.ts, help/screenshots/sample-data.ts). One picture: `pnpm help:screenshots -g plan-details`.
 */
export default defineConfig({
  testDir: './help/screenshots',
  testMatch: '*.shots.ts',
  fullyParallel: true,
  reporter: 'list',
  outputDir: './test-results/help',
  use: {
    ...devices['Desktop Chrome'],
    baseURL: `http://localhost:${PORT}`,
    timezoneId: 'Europe/Berlin',
    viewport: { width: 960, height: 1400 },
    deviceScaleFactor: 1.5,
    contextOptions: { reducedMotion: 'reduce' },
  },
  webServer: {
    command: 'pnpm nuxt build && node .output/server/index.mjs',
    url: `http://localhost:${PORT}`,
    env: { PORT: String(PORT) },
    timeout: 240_000,
    reuseExistingServer: false,
  },
})
