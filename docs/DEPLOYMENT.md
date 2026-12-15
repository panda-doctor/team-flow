# TeamFlow 部署与运维文档（DEPLOYMENT）

> 文档版本：v1.0  
> 状态：开发基线  
> 更新日期：2026-12-15
> 关联文档：[TECHNICAL_DESIGN.md](./TECHNICAL_DESIGN.md)、[API.md](./API.md)、[TESTING.md](./TESTING.md)

## 1. 部署目标与拓扑

本项目采用 Docker Compose 部署 MVP，Nginx 作为统一入口，Spring Boot 提供 REST API 和 WebSocket，Vue 3 构建为静态资源，PostgreSQL 保存业务数据，Redis 提供缓存和限流。

```text
Internet
   │ HTTPS :443
   ▼
Nginx
   ├── /          → Vue 3 静态资源
   ├── /api/**    → backend:8080
   └── /ws        → backend:8080 (WebSocket Upgrade)
                         │
                  ┌──────┴──────┐
                  ▼             ▼
              PostgreSQL      Redis
```

### 1.1 MVP 部署边界

- MVP 使用单个后端实例。
- PostgreSQL 和 Redis 仅加入内部 Docker 网络，不向公网发布端口。
- 当前不实现 WebSocket Presence/在线状态；不得宣称支持多实例在线状态一致性。
- Outbox 使用 PostgreSQL 后台投递器，不部署 RabbitMQ。
- 文件或静态资源若后续需要持久化，必须单独定义存储方案及备份策略；当前 MVP 不把文件管理作为核心交付项。

## 2. 环境要求

### 2.1 本地开发环境

| 组件 | 要求 |
|---|---|
| Java | JDK 21 |
| Maven | 使用项目 Maven Wrapper，或满足项目锁定版本 |
| Node.js | 使用项目 `.nvmrc` / `engines` 锁定版本 |
| 包管理器 | npm，提交 `package-lock.json` |
| Docker | 支持 Docker Compose v2 |
| Git | 版本管理 |

### 2.2 生产/演示环境

- Linux VPS 或受支持的容器平台。
- 可用的 80/443 网络入口。
- 持久化磁盘用于 PostgreSQL 数据。
- 已配置的域名与 TLS 证书。
- 可用的备份存储位置。
- 不将 PostgreSQL、Redis 管理端口暴露到公网。

具体 CPU、内存和磁盘容量应根据并发与数据量测试确定，不在未压测前承诺固定承载能力。

## 3. 仓库与部署目录建议

```text
TeamFlow/
├── teamflow-server/
│   └── Dockerfile
├── teamflow-web/
│   └── Dockerfile
├── deploy/
│   ├── docker-compose.yml
│   ├── .env.example
│   ├── nginx/
│   │   └── default.conf
│   └── scripts/
│       ├── backup-postgres.sh
│       └── restore-postgres.sh
├── docs/
└── README.md
```

Dockerfile 与各自服务源码同目录，使 Compose 的 `build.context` 与 `dockerfile` 无需跨目录引用；`deploy/` 只保留编排、Nginx 与运维脚本。

生产环境的真实 `.env` 文件不得提交到 Git。仓库仅提交不含真实凭证的 `.env.example`。

## 4. 环境变量规范

建议变量：

| 变量 | 用途 | 敏感性 |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Spring profile | 否 |
| `DB_HOST` / `DB_PORT` | PostgreSQL 地址 | 否 |
| `DB_NAME` | 数据库名 | 否 |
| `DB_USERNAME` | 数据库用户 | 视环境而定 |
| `DB_PASSWORD` | 数据库密码 | 是 |
| `REDIS_HOST` / `REDIS_PORT` | Redis 地址 | 否 |
| `REDIS_PASSWORD` | Redis 密码 | 是（如启用） |
| `JWT_SECRET` | Token 签名密钥；生产必填且少于 32 字节或复用开发值将启动失败 | 是 |
| `JWT_ACCESS_TTL` | Access Token 有效期 | 否 |
| `JWT_REFRESH_TTL` | Refresh Token 有效期 | 否 |
| `APP_WEBSOCKET_ALLOWED_ORIGINS` | 生产 WebSocket 允许来源（逗号分隔）；prod 必填 | 否 |
| `RATE_LIMIT_AUTH_REGISTER_PER_MINUTE` | 注册限流（IP 与账号双桶） | 否 |
| `RATE_LIMIT_AUTH_LOGIN_PER_MINUTE` | 登录限流（IP 与账号双桶） | 否 |
| `RATE_LIMIT_AUTH_REFRESH_PER_MINUTE` | 刷新限流（IP） | 否 |
| `RATE_LIMIT_SEARCH_PER_MINUTE` | 搜索限流（用户） | 否 |
| `COOKIE_SECURE` | 是否启用 Secure Cookie | 否 |
| `COOKIE_SAME_SITE` | Cookie SameSite 策略 | 否 |

### 4.1 配置要求

- 不允许在 YAML、Dockerfile、代码或仓库中硬编码生产凭证。
- JWT 密钥必须满足安全随机性要求，并通过 Secret 管理。
- 不再隐式激活 `dev` profile；生产必须显式设置 `SPRING_PROFILES_ACTIVE=prod`，本地开发显式设置 `dev`。`prod` 下缺少 `JWT_SECRET` 或复用仓库开发密钥会阻止启动；`APP_WEBSOCKET_ALLOWED_ORIGINS` 为空或为 `*` 同样阻止启动。
- 测试、开发、生产环境使用不同凭证。
- 生产 Cookie 必须启用 Secure、HttpOnly，并根据部署域名配置 SameSite 与 CSRF。
- 生产仅信任 Nginx 传入的 `X-Forwarded-*`（`server.forward-headers-strategy: native`）；后端端口不直接暴露。认证限流按真实客户端 IP 与归一化账号双维度计算。

### 4.1 数据库扩展要求

- V4 迁移会执行 `CREATE EXTENSION pg_trgm`。托管 PostgreSQL 若应用账号不是超级用户，需由 DBA 预装 `pg_trgm`，或显式授予 `CREATE EXTENSION` 权限，否则迁移会失败。
- V6 迁移移除未使用的 `idx_document_search_fts`；`pg_trgm` 索引保留，用于文档部分匹配检索。
- 升级前请确认 `pg_trgm` 已可用：`SELECT extname FROM pg_extension WHERE extname = 'pg_trgm';`

## 5. Docker Compose 设计

下面是服务拓扑示意，正式使用时需要补全镜像锁定、环境变量、健康检查、资源限制、网络和日志策略。

```yaml
services:
  nginx:
    image: nginx:stable
    restart: unless-stopped
    ports:
      - "80:80"
      - "443:443"
    depends_on:
      - frontend
      - backend
    networks:
      - edge
      - internal

  frontend:
    build:
      context: ../teamflow-web
      dockerfile: Dockerfile
    restart: unless-stopped
    networks:
      - internal

  backend:
    build:
      context: ../teamflow-server
      dockerfile: Dockerfile
    restart: unless-stopped
    env_file:
      - .env
    depends_on:
      postgres:
        condition: service_healthy
      redis:
        condition: service_healthy
    networks:
      - internal

  postgres:
    image: postgres:17
    restart: unless-stopped
    environment:
      POSTGRES_DB: ${DB_NAME}
      POSTGRES_USER: ${DB_USERNAME}
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    volumes:
      - postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${DB_USERNAME} -d ${DB_NAME}"]
      interval: 10s
      timeout: 5s
      retries: 10
    networks:
      - internal

  redis:
    image: redis:7
    restart: unless-stopped
    command: ["redis-server", "--appendonly", "yes"]
    volumes:
      - redis_data:/data
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]
      interval: 10s
      timeout: 5s
      retries: 10
    networks:
      - internal

volumes:
  postgres_data:
  redis_data:

networks:
  edge:
  internal:
    internal: true
```

注意：Compose 文件中的环境变量插值需要在执行目录中存在有效 `.env`；生产配置还应评估 Redis 密码、镜像 digest、TLS 证书挂载、日志轮转、资源限制和非 root 用户。示例中的 Nginx 到应用的路由应在 `default.conf` 中明确配置。

## 6. Dockerfile 要求

### 6.1 后端

- 使用多阶段构建。
- 构建阶段使用 Maven + JDK 21。
- 运行阶段使用兼容 Java 21 的精简 JRE 镜像。
- 运行容器使用非 root 用户。
- 不在镜像内写入真实密钥。
- 容器暴露应用端口 8080，仅供内部网络访问。
- 对 JVM 内存和容器限制进行匹配配置。

### 6.2 前端

- 构建阶段执行 `npm ci` 和生产构建。
- 使用 Nginx 或其他静态 Web 服务器提供构建产物。
- API 基础路径使用环境配置或同源 `/api` 代理，避免将开发地址写入生产包。
- 前端构建不得包含数据库密钥、JWT Secret 或其他服务端机密。

## 7. Nginx 配置要点

- HTTP 80 仅用于跳转 HTTPS（本地开发场景除外）。
- `/` 转发或提供前端静态资源。
- `/api/` 反向代理到后端。
- `/ws` 精确匹配并配置 `Upgrade` 和 `Connection` 头，允许 WebSocket Upgrade；不要使用只匹配 `/ws/` 的前缀配置。
- 合理配置请求体大小、超时和代理头。
- TLS 使用受信任证书，定期续期。
- 不对公网暴露数据库、Redis 或 Actuator 敏感端点。
- 统一响应头：`Referrer-Policy: strict-origin-when-cross-origin`、`X-Content-Type-Options: nosniff`、`X-Frame-Options: DENY`，以及限制同源脚本的 CSP；连接来源允许 `ws:`/`wss:` scheme、图片来源允许 HTTPS，是当前显式放宽项。配置位于 `deploy/nginx/default.conf`，由前端配置测试校验关键头与允许范围。

WebSocket 代理需要保留 Upgrade 相关请求头，并设置适合长连接的读超时。Nginx 超时、应用 WebSocket 心跳和客户端重连策略应配套验证。

## 8. 数据库迁移与发布流程

### 8.1 Flyway

- Schema 由 Flyway 迁移管理。
- 发布前先在测试环境执行迁移。
- 生产迁移前执行数据库备份。
- 已执行迁移不可修改；新增迁移修复结构。
- 对可能锁表或耗时的迁移单独评估。

### 8.2 推荐发布步骤

1. 拉取指定 Git commit 或镜像 tag。
2. 确认环境变量和 Secret 已配置。
3. 执行数据库备份。
4. 启动/检查 PostgreSQL 与 Redis。
5. 执行 Flyway 迁移。
6. 启动新版本后端和前端。
7. 执行 readiness/health 检查。
8. 执行关键 API 冒烟测试。
9. 确认 Nginx 路由、HTTPS 和 WebSocket。
10. 记录发布版本和结果。

如健康检查失败，应停止流量切换并按回滚预案处理。数据库迁移回滚不能简单依赖切换旧镜像；破坏性 Schema 变更需采用向前兼容的扩展/迁移/收缩策略。

## 9. GitHub Actions CI/CD

建议流水线：

```text
Pull Request / Push
        ↓
Checkout
        ↓
Java 21 + Maven Wrapper
        ↓
mvn verify（单测与集成测试）
        ↓
Node + npm ci
        ↓
ESLint + Vitest + Frontend Build
        ↓
Docker Build
        ↓
（主分支/发布标签）镜像发布
        ↓
部署与健康检查
```

要求：

- PR 必须通过后端测试、前端检查及构建。
- 集成测试使用 Testcontainers，CI Runner 必须支持 Docker。
- 生产部署凭证使用 GitHub Secrets 或受控部署 Secret。
- 生产发布使用明确版本 tag，不使用浮动 `latest` 作为唯一回滚标识。
- 保留上一个可用镜像版本与发布记录。

## 10. 健康检查与监控

### 10.1 健康检查

使用 Spring Boot Actuator，至少区分：

- Liveness：应用进程是否仍能工作。
- Readiness：应用是否准备好接收流量，包括必要依赖状态。

不要把所有外部系统短暂抖动都简单映射成进程死亡；健康检查策略应与容器重启策略配合。

### 10.2 指标与日志

- Micrometer 采集 HTTP 请求、JVM、线程池和数据库连接池指标。
- 结构化日志包含时间、级别、服务名、TraceId、请求路径和必要上下文。
- 禁止记录密码、Token、Cookie、密钥及敏感请求体。
- 监控 Outbox 待投递数量、失败数、最老待处理事件年龄。
- 对 5xx 比例、数据库不可用、磁盘空间不足和备份失败设置告警。

### 10.3 Outbox DEAD 事件运维

Outbox worker 连续失败达到 5 次后进入 `DEAD`，不会继续自动重试。运维人员先执行
`deploy/scripts/outbox-dead-list.sql` 查看事件与 `last_error`，定位数据库/代码原因并修复后，
再执行 `deploy/scripts/outbox-dead-replay.sql` 重投单个事件：

```bash
docker compose exec -T postgres psql -U "$DB_USERNAME" -d "$DB_NAME" \
  -v outbox_id=123 -f /path/to/outbox-dead-replay.sql
```

重投会重置 `retry_count`、租约与错误信息；不要在没有确认问题已修复时批量重投。
不提供公开业务接口，避免越权查询或重放事件。

### 10.4 任务-文档关联保留与清理

MVP 不物理清理任务/文档软删除后的 `task_documents` 行：这些行用于保留关联历史，API 查询会连接任务与文档并过滤 `deleted_at IS NULL`。V11 为反向查询增加 `(workspace_id, document_id)` 索引，并替换通知用户维度索引。

使用 `deploy/scripts/task-document-orphan-report.sql` 定期查看各工作区已不再可见的关联数量；当前策略是“保留并监控”，不在业务事务或定时任务中自动删除。若容量评估后需要清理，必须备份、人工确认范围后执行受控 SQL，并同步该策略与审计记录。

## 11. 备份与恢复

- PostgreSQL 采用定期逻辑备份或经过验证的物理备份方案。
- 初期至少每日备份，保留策略按演示/生产需求确定。
- 备份文件存储在与数据库卷不同的位置。
- 对备份进行加密和访问控制。
- 定期执行恢复演练，验证备份文件可恢复且应用可正常读写。
- Redis 主要存储缓存和短期状态；其持久化策略不替代 PostgreSQL 备份。

恢复演练必须记录：备份时间、恢复耗时、恢复后数据检查、应用冒烟测试结果。

## 12. 安全检查清单

- [ ] PostgreSQL、Redis 不暴露公网端口。
- [ ] 生产环境使用 HTTPS。
- [ ] Cookie 使用 Secure、HttpOnly 与合理 SameSite。
- [ ] Refresh Token 写接口具备 CSRF 防护。
- [ ] JWT Secret、DB Password 使用 Secret 管理。
- [ ] CORS 使用白名单。
- [ ] 容器使用非 root 用户。
- [ ] Actuator 敏感端点受到保护。
- [ ] Nginx 与应用日志不泄露凭证。
- [ ] 数据库有持久化卷和备份策略。
- [ ] 已完成一次真实恢复演练。
- [ ] 镜像与依赖版本经过锁定和安全检查。

## 13. 故障排查顺序

1. 确认容器是否运行及重启次数。
2. 查看 Nginx 错误日志和访问日志。
3. 查看 Spring Boot 日志中的 TraceId。
4. 检查 Actuator health/readiness。
5. 检查 PostgreSQL 连接、连接池和迁移状态。
6. 检查 Redis 连接、认证与内存状态。
7. 检查 Outbox 待投递及失败事件。
8. 检查 WebSocket Upgrade、心跳和客户端重连。
9. 必要时回滚应用镜像，并单独评估数据库迁移兼容性。
