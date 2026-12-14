import { defineConfig, devices } from '@playwright/test'

// 本地运行：npx playwright test（需本机 PostgreSQL/Redis；webServer 可复用已启动服务）
export default defineConfig({
  testDir: './e2e',
  timeout: 120_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  reporter: [['list'], ['html', { open: 'never', outputFolder: 'playwright-report' }]],
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: [
    {
      command: process.platform === 'win32'
        ? 'mvnw.cmd -B -DskipTests spring-boot:run'
        : './mvnw -B -DskipTests spring-boot:run',
      cwd: '../teamflow-server',
      url: 'http://127.0.0.1:8080/actuator/health',
      reuseExistingServer: true,
      timeout: 180_000,
      env: {
        DB_USERNAME: process.env.DB_USERNAME ?? 'root',
        DB_PASSWORD: process.env.DB_PASSWORD ?? '123456',
        REDIS_PASSWORD: process.env.REDIS_PASSWORD ?? '123456',
      },
    },
    {
      command: 'npm run dev -- --port 5173',
      cwd: '.',
      url: 'http://localhost:5173',
      reuseExistingServer: true,
      timeout: 60_000,
    },
  ],
})
