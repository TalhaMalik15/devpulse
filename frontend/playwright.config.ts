import { defineConfig, devices } from '@playwright/test'

// End-to-end tests: a real browser drives the real dashboard, served by the real Spring Boot jar,
// backed by real PostgreSQL. Only GitHub is replaced, by e2e/fake-github.mjs, so every run sees the
// same data and never hits GitHub's rate limit.
//
// Prerequisites (CI does all of this; see .github/workflows/ci.yml and docs/testing.md):
//   1. PostgreSQL running with the devpulse database (locally: `docker compose up -d db`)
//   2. The jar built with the dashboard inside: `npm run build` then `./gradlew bootJar`
//   3. Chromium for Playwright: `npx playwright install chromium`
// Then: `npm run e2e`

const BACKEND_PORT = 8080
const FAKE_GITHUB_PORT = 9999

export default defineConfig({
  testDir: './e2e',
  fullyParallel: false, // the tests share one database, so they run one after another
  workers: 1,
  forbidOnly: !!process.env.CI, // a stray test.only must never silently skip the rest in CI
  retries: 0, // a flaky test is a bug to fix, not to retry away
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: `http://127.0.0.1:${BACKEND_PORT}`,
    trace: 'retain-on-failure', // a step-by-step recording of any failing test, viewable in the HTML report
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: [
    {
      command: 'node e2e/fake-github.mjs',
      url: `http://127.0.0.1:${FAKE_GITHUB_PORT}/repos/react/react`,
      env: { FAKE_GITHUB_PORT: String(FAKE_GITHUB_PORT) },
      reuseExistingServer: !process.env.CI,
    },
    {
      command: [
        'java -jar ../backend/build/libs/devpulse.jar',
        `--server.port=${BACKEND_PORT}`,
        `--github.api-base-url=http://127.0.0.1:${FAKE_GITHUB_PORT}`,
        '--devpulse.sync.enabled=false', // the test triggers syncs itself, at known moments
      ].join(' '),
      url: `http://127.0.0.1:${BACKEND_PORT}/api/health`,
      timeout: 120_000,
      reuseExistingServer: !process.env.CI,
      stdout: 'pipe',
    },
  ],
})
