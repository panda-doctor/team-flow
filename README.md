# TeamFlow

多租户团队协作与任务管理平台。技术栈与验收口径见 `docs/`：

- 项目总纲与里程碑：[PROJECT_PLAN.md](docs/PROJECT_PLAN.md)
- 架构、数据模型、安全：[TECHNICAL_DESIGN.md](docs/TECHNICAL_DESIGN.md)
- REST/STOMP 接口规范：[API.md](docs/API.md)
- 部署与运维：[DEPLOYMENT.md](docs/DEPLOYMENT.md)
- 测试策略与门禁：[TESTING.md](docs/TESTING.md)

## 仓库结构

```text
TeamFlow/
├── teamflow-server/      # Spring Boot 4.1.3 + Java 21 后端
├── teamflow-web/         # Vue 3 + TypeScript + Vite 前端
├── deploy/               # Docker Compose、Nginx、备份脚本
├── docs/                 # 项目文档基线
└── .github/workflows/    # CI
```

## 前置条件

| 组件 | 版本 |
|---|---|
| JDK | 21 |
| Maven | 使用 `teamflow-server/mvnw` |
| Node.js | 24.x（见 `teamflow-web/.nvmrc`） |
| PostgreSQL | 17 |
| Redis | 7 |
| Docker | 仅集成测试与部署需要 |

## 本地开发

```bash
# 后端（需要 PostgreSQL 17 与 Redis 7）
cd teamflow-server
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run

# 后端测试（单元测试不需要 Docker）
./mvnw test

# 前端
cd teamflow-web
npm ci
npm run dev                     # http://localhost:5173，/api 与 /ws 代理到 8080
```

国内网络首次安装较慢时可用 `npm install --registry=https://registry.npmmirror.com`。当前 `package-lock.json`
记录的是 npmmirror 源；若 CI 网络无法访问该镜像，可用
`npm install --package-lock-only --registry=https://registry.npmjs.org` 重新生成 lockfile。

默认连接（可用环境变量覆盖）：`DB_HOST/DB_PORT/DB_NAME/DB_USERNAME/DB_PASSWORD`、
`REDIS_HOST/REDIS_PORT/REDIS_PASSWORD`。

基础 `application.yml` 不包含数据库/Redis 凭据：本地默认 `dev` profile 提供
`root/123456` 与 Redis 密码 `123456` 的本机默认值（`application-dev.yml`），生产使用 `prod` profile
必须通过 `DB_USERNAME`、`DB_PASSWORD`、`REDIS_PASSWORD` 注入；可用 `SPRING_PROFILES_ACTIVE` 切换。

```bash
# E2E（本地需 PostgreSQL/Redis 与已安装的 Chromium）
cd teamflow-web
$env:PLAYWRIGHT_BROWSERS_PATH = "D:\TestTools\playwright-browsers"   # 新终端需设置或写入用户环境变量
npm run test:e2e

# 性能基线（k6 位于 D:\TestTools\k6\k6-v2.4.0-windows-amd64\k6.exe）
& "D:\TestTools\k6\k6-v2.4.0-windows-amd64\k6.exe" run --summary-export=perf/k6/result.json perf/k6/baseline.js
```

## 容器化部署

```bash
cd deploy
cp .env.example .env            # 填写真实凭证，禁止提交
docker compose up -d --build
```

本地 80/443 已被占用时，在 `.env` 中设置 `HTTP_PORT` / `HTTPS_PORT` 覆盖宿主机端口。

## 开发约定

- 数据库结构只能通过 `teamflow-server/src/main/resources/db/migration` 下的 Flyway 迁移变更。
- 所有工作区业务查询必须带 `workspace_id` 条件，并过滤 `deleted_at IS NULL`。
- 枚举取值以 `docs/TECHNICAL_DESIGN.md` 5.6 与 `com.teamflow.domain.enums` 为准，两处必须同步。
