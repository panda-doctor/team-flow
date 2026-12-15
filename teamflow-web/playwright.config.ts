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
      timeout: 300_000,
      env: {
        // 本地凭据由后端 dev profile 提供，CI 通过服务容器与环境变量覆盖
        SPRING_PROFILES_ACTIVE: process.env.SPRING_PROFILES_ACTIVE ?? 'dev',
        // E2E 会在单分钟内创建多组账号；认证限流由后端单测与 Redis 集成用例覆盖
        RATE_LIMIT_AUTH_REGISTER_PER_MINUTE: '1000',
        RATE_LIMIT_AUTH_LOGIN_PER_MINUTE: '1000',
        RATE_LIMIT_AUTH_REFRESH_PER_MINUTE: '1000',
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
