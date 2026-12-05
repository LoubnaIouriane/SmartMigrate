import { defineConfig, devices } from '@playwright/test'

export default defineConfig({
  testDir: './e2e',
  timeout: 330_000,
  expect: { timeout: 10_000 },
  workers: 1,
  use: { baseURL: process.env.SMARTMIGRATE_E2E_URL || 'http://127.0.0.1:5173', trace: 'retain-on-failure' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: process.env.SMARTMIGRATE_E2E_EXTERNAL === '1' ? undefined : [
    {
      command: process.env.SMARTMIGRATE_E2E_BACKEND_COMMAND || 'mvn spring-boot:run',
      cwd: '../backend',
      url: 'http://127.0.0.1:8080/api/projects',
      env: {
        SPRING_DATASOURCE_URL: 'jdbc:h2:mem:browser_tests',
        SMARTMIGRATE_STORAGE: './target/e2e-projects',
      },
      timeout: 120_000,
    },
    {
      command: 'npm run dev -- --strictPort',
      url: 'http://127.0.0.1:5173',
      timeout: 60_000,
    },
  ],
})