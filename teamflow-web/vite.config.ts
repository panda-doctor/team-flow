// 开发服务器把 /api 与 /ws 代理到本地后端，避免开发阶段跨域。
import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/ws': {
        target: 'ws://localhost:8080',
        ws: true,
      },
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: false,
    // Element Plus 通过全量 app.use 引入，独立 vendor chunk 预算 1,000 kB（minified），
    // 应用入口与路由 chunk 单独控制在更小预算内；超出任一预算时构建仍告警。
    chunkSizeWarningLimit: 1000,
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            {
              name: 'element-plus',
              test: /node_modules[\\/](element-plus|@element-plus)[\\/]/,
              priority: 30,
            },
            {
              name: 'vue-vendor',
              test: /node_modules[\\/](@vue|vue|pinia|vue-router)[\\/]/,
              priority: 20,
            },
            {
              name: 'markdown',
              test: /node_modules[\\/](marked|dompurify)[\\/]/,
              priority: 10,
            },
          ],
        },
      },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    include: ['src/**/*.spec.ts'],
    coverage: {
      provider: 'v8',
      reporter: ['text', 'html', 'json-summary'],
      reportsDirectory: 'coverage',
      // 行覆盖率门禁聚焦前端逻辑层；页面交互由 Playwright E2E 覆盖
      include: ['src/api/**/*.ts', 'src/stores/**/*.ts', 'src/realtime/**/*.ts', 'src/router/**/*.ts'],
      exclude: ['src/**/*.spec.ts', 'src/api/types.ts'],
      thresholds: {
        lines: 70,
      },
    },
  },
})
