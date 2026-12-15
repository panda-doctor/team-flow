# TeamFlow 测试策略与验收规范（TESTING）

> 文档版本：v1.0  
> 状态：开发基线  
> 更新日期：2026-12-15
> 关联文档：[TECHNICAL_DESIGN.md](./TECHNICAL_DESIGN.md)、[API.md](./API.md)、[DEPLOYMENT.md](./DEPLOYMENT.md)

## 1. 测试目标

测试用于验证 TeamFlow 的业务正确性、租户隔离、权限安全、并发控制、实时协作、数据一致性及部署可靠性。测试不是只追求覆盖率；高风险业务路径必须有可重复的自动化验证。

### 1.1 质量原则

1. 权限、租户隔离及数据完整性优先于页面覆盖率。
2. 数据库集成测试使用真实 PostgreSQL 容器，不用 H2 替代 PostgreSQL 行为。
3. Redis 相关集成测试应验证真实 Redis 语义。
4. WebSocket 必须测试连接认证、订阅授权和断线恢复。
5. 并发与 Outbox 必须验证冲突、重试和幂等。
6. E2E 测试覆盖关键用户路径，不追求所有 UI 细节端到端化。
7. 测试结果必须记录版本、环境和执行命令。

## 2. 测试技术栈

| 测试层级 | 工具 | 主要范围 |
|---|---|---|
| 后端单元测试 | JUnit 5、Mockito | Service、状态机、权限规则、工具类 |
| Controller 测试 | MockMvc | 参数校验、HTTP 状态码、错误响应 |
| 数据库集成测试 | Testcontainers PostgreSQL（`org.testcontainers:testcontainers-postgresql` 2.0.5） | Flyway、Mapper SQL、复合外键、事务 |
| Redis 集成测试 | Testcontainers `GenericContainer("redis:7")` | 缓存、限流、失效逻辑 |
| WebSocket 测试 | Spring WebSocket/STOMP test client | CONNECT、SUBSCRIBE、SEND、广播 |
| 前端单元测试 | Vitest | 组件、Pinia store、composables、工具函数 |
| E2E 测试 | Playwright | 登录、工作区、任务看板、评论、文档 |
| 性能测试 | k6 | API 延迟、并发、错误率 |
| 代码结构检查 | ArchUnit（强制门禁） | 分层依赖与模块边界；见 `ModuleBoundaryTest` |

Testcontainers 2.x 的模块坐标带 `testcontainers-` 前缀（如 `testcontainers-postgresql`、`testcontainers-junit-jupiter`）；旧坐标 `org.testcontainers:postgresql` 最高只到 1.21.4，不得继续使用。Testcontainers 官方不提供 Redis 模块，Redis 容器测试使用 `GenericContainer("redis:7")`。

## 3. 测试环境与数据

### 3.1 环境要求

- Java 21。
- Maven Wrapper。
- Node.js 与 npm 版本遵循仓库锁定配置。
- Docker 可用，以运行 Testcontainers。
- 测试使用独立数据库和随机化/可清理测试数据。

### 3.2 标准测试数据

至少准备：

- 用户 Alice：Workspace A 的 OWNER。
- 用户 Bob：Workspace A 的 MEMBER。
- 用户 Carol：Workspace A 的 VIEWER。
- 用户 Dave：Workspace B 的 OWNER。
- Workspace A 与 Workspace B 各包含项目、任务和文档。
- Workspace A 中存在不同状态的任务及不同优先级任务。
- 至少两名成员同时编辑同一任务的并发测试数据。

测试数据必须覆盖：同租户访问、跨租户访问、非成员访问、只读角色、资源已删除、邀请过期和令牌撤销等情形。

## 4. 后端单元测试

### 4.1 必测组件

| 组件 | 测试重点 |
|---|---|
| PermissionManager | 角色权限、成员身份、资源归属 |
| TaskStateMachine | 合法/非法状态转换 |
| TaskService | 乐观锁、业务事务、历史记录 |
| InvitationService | Token 哈希、过期、撤销、一次性接受 |
| RefreshSessionService | Rotation、重放检测、撤销 |
| OutboxPublisher | 重试策略、状态转换、幂等处理 |
| NotificationService | 用户隔离、未读数量、重复事件处理 |
| SearchService | 工作区过滤、空查询、分页和排序参数校验 |

### 4.2 状态机测试矩阵

| 当前状态 | 目标状态 | 预期 |
|---|---|---|
| TODO | IN_PROGRESS | 允许 |
| TODO | CANCELLED | 允许 |
| TODO | DONE | 拒绝 |
| IN_PROGRESS | BLOCKED | 允许 |
| IN_PROGRESS | DONE | 允许 |
| BLOCKED | IN_PROGRESS | 允许 |
| BLOCKED | CANCELLED | 允许 |
| DONE | IN_PROGRESS | 允许（重新打开） |
| CANCELLED | TODO | 允许（恢复） |
| CANCELLED | DONE | 拒绝 |

实现应以 [TECHNICAL_DESIGN.md](./TECHNICAL_DESIGN.md) 中的状态转换矩阵为准；如业务规则调整，必须同步更新测试和文档。

## 5. 数据库与多租户集成测试

使用 Testcontainers 启动真实 PostgreSQL，验证 Flyway 从空数据库迁移、Mapper SQL、事务及数据库约束。

### 5.0 已入库的接口级集成测试

`teamflow-server/src/test/java/com/teamflow/integration/AuthWorkspaceIntegrationTest.java`（35 个接口级/并发/STOMP 用例）

| 覆盖点 | 断言 |
|---|---|
| Flyway 空库迁移 | 容器启动后注册即依赖迁移表，失败则测试失败 |
| 认证 | 注册 201、重复邮箱 409、错误密码 401、无 Token 401、`/me` 200；登出/会话撤销后旧 Access Token 401 |
| Refresh 轮换与 CSRF | 携带 `XSRF-TOKEN` Cookie 与同名头刷新 200，缺 CSRF 403，旧令牌宽限外重放 401，令牌族撤销后当前令牌 401 |
| 租户隔离 | 非成员访问工作区 404 |
| 邀请 | 创建 201、接受 200、重复接受 409、MEMBER 邀请 403 |
| 软删除与并发 | 删除工作区 204 后读取 404；项目生命周期行锁、OWNER 转让/移除并发、任务负责人清理与 reindex 版本 |
| 审计与通知 | 工作区生命周期审计、删除后仅最后 OWNER 可查、失效成员历史通知过滤 |
| 搜索与文档 | 中英文/数字/特殊字符/短词、GIN 计划验证、列表与搜索不投影全文、审计与关联 |
| 实时与撤销 | STOMP 授权/推送、成员移除/工作区删除/禁用账号关闭会话、重复 eventId 通知幂等 |

执行方式与限制：

- 类上使用 `@Testcontainers(disabledWithoutDocker = true)`：**无 Docker 的本地环境自动跳过**；这只用于本地可运行性，不能作为验收证据。
- CI（GitHub Actions Ubuntu runner 自带 Docker）执行 `./mvnw verify`；随后扫描 Surefire 报告，发现任何 `Skipped: >0` 即失败。另有 `backend-coverage` job 执行 `./mvnw -Pcoverage verify`，只运行不依赖 Spring 上下文/容器的单元测试并上传 JaCoCo 报告。
- 本类仍把应用 Redis 指向不可达端口并调高认证限流测试窗口，用于覆盖本地限流兜底与不依赖 Redis 的接口行为；真实 Redis 由 `RedisMemberRoleCacheTest`（2 个）和 `RateLimitServiceRedisTest`（3 个，原子窗口、TTL 修复、并发不超限）覆盖。当前容器测试共 40 个（PostgreSQL 集成 35 + Redis 5）。

接口契约层的快速测试（不启动 Spring 容器）见
`src/test/java/com/teamflow/auth/AuthControllerValidationTest.java`，覆盖 DTO 校验与 201/400/409/统一响应结构。

### 5.1 必测用例

- Flyway 在空数据库上完整执行。
- 迁移完成后核心表、约束和索引存在。
- Workspace A 的成员不能读取 Workspace B 任务。
- Workspace A 的用户不能通过伪造路径 ID 修改 Workspace B 项目。
- `workspace_id` 与 `project_id` 不匹配的任务插入被复合外键拒绝。
- 应用层拒绝跨工作区/非活跃成员负责人；数据库复合外键只保证成员行存在，不替代活跃状态校验。
- 评论引用其他工作区任务被拒绝。
- 任务与文档跨工作区关联被拒绝。
- 文档搜索不得返回其他工作区数据。
- 事务失败时任务更新、历史记录、审计和 Outbox 事件保持一致回滚。
- 软删除后默认查询不返回该资源；任务历史与审计行保留在数据库，但任务历史 API 对已删任务/项目/工作区返回 404；审计记录通过删除后的授权规则查询。
- 删除项目级联软删其下任务，`task_history` 行保留供数据库/运维追溯，不作为已删任务 API 的可访问承诺。
- 移除成员时在同一事务清空其活跃任务负责人（递增 version）并保留任务历史；重新邀请时复用原成员行并清除 `deleted_at`，成员唯一约束仍成立。
- 已软删除的成员、项目、任务不会触发复合外键失败，但业务层访问返回 404。

### 5.2 SQL 与索引测试

- 使用代表性数据执行关键查询。
- 使用 `EXPLAIN (ANALYZE, BUFFERS)` 检查任务看板和搜索查询。
- 确认工作区过滤条件存在。
- 避免仅凭索引已创建就判定优化成功。
- 对索引使用及 P95 结果保存测试记录。

## 6. 认证与权限安全测试

### 6.1 JWT 与 Refresh Token

- 未携带 Access Token 访问受保护 API 返回 401。
- 无效、篡改、过期 Access Token 返回 401。
- Refresh Cookie 缺失或无效时刷新失败。
- 正常刷新后旧 Refresh Token 失效。
- 同一旧 Refresh Token 重放能够触发检测策略。
- 并发刷新不能产生两个都有效的后继令牌。
- 登出后当前 Refresh Session 被撤销。
- 撤销设备会话后该 Refresh Token 不能继续刷新。
- Cookie 写操作的 CSRF 策略经过测试。

### 6.2 RBAC 与租户测试

| 场景 | 预期 |
|---|---|
| OWNER 管理工作区 | 允许 |
| ADMIN 删除工作区 | 403 |
| MEMBER 创建任务 | 按业务策略允许 |
| VIEWER 修改任务 | 403 |
| 已认证成员角色权限不足（资源可见） | 403 |
| 非成员读取工作区 | 404（按跨租户不可见处理） |
| 用户伪造 actorId | 服务端忽略并使用认证主体 |
| 跨工作区项目/任务 ID | 404，禁止读取或修改 |
| 成员角色变更后再次请求 | 新权限立即生效，不受旧缓存影响 |
| 成员移除后再次请求 | 后续 API 和 WebSocket 订阅被拒绝 |

对外错误语义按三类区分：未认证 401；已认证但角色权限不足且资源可见 403；资源不存在或跨工作区访问不可见 404。不得把所有授权失败统一成 404，也不应把跨租户资源暴露为 403。

## 7. 并发与一致性测试

### 7.1 乐观锁

1. 两个客户端读取同一任务，获得相同 version。
2. 客户端 A 提交更新并成功，version 加一。
3. 客户端 B 使用旧 version 更新。
4. B 收到 409，数据库不发生覆盖写。

同时验证历史记录只记录成功的状态变化。

### 7.2 任务拖拽

- 同列拖拽后 position 顺序正确。
- 跨状态列拖拽遵守状态机。
- 并发移动发生冲突时返回可识别错误。
- position 间隔不足时重排结果唯一且稳定。
- 任务不能被移动到其他工作区或不允许的项目。
- 同一看板列并发移动由 advisory lock 串行化：不出现部分写入，不出现两条任务写入相同 position 后顺序错乱。
- 跨列移动按固定顺序获取源列与目标列锁，不产生死锁。
- advisory lock 等待超时返回 409 `BUSINESS_CONFLICT`，客户端可重试且失败请求不产生任何写入。

### 7.3 Transactional Outbox

- 业务更新与 Outbox 记录在同一事务提交。
- 业务事务回滚时不留下已提交 Outbox 事件。
- 投递成功后状态变为 PUBLISHED。
- 投递失败按退避策略重试。
- 超出最大重试次数转入 DEAD。
- 同一 eventId 重复投递不产生重复通知或重复业务副作用。
- 多个投递 Worker 使用行锁领取任务时不应同时处理同一条事件。
- WebSocket 推送失败不回滚已提交的业务数据。

## 8. WebSocket/STOMP 测试

### 8.1 连接与授权

- 无 Token 的 CONNECT 被拒绝。
- 无效或过期 Token 的 CONNECT 被拒绝。
- 有效成员可连接。
- Workspace A 用户订阅 Workspace B topic 被拒绝。
- VIEWER 的订阅与写入权限按规则执行。
- 客户端向 `/topic/**` 直接 SEND 被拒绝。
- 非白名单 `/app/**` 目的地被拒绝。
- 被移除成员的后续订阅被拒绝。

### 8.2 实时行为

- 任务更新产生正确事件。
- 评论创建产生正确事件。
- 个人通知只发送给对应 Principal。
- 事件 payload 不包含密码、Token 等敏感字段。
- 客户端断线重连后通过 REST 重新拉取快照。
- 重新拉取后前端展示与数据库最终状态一致。

## 9. 搜索测试

### 9.1 中文 POC 语料

在项目开发初期准备固定测试语料，至少包括：

- 连续中文标题。
- 中文正文中的短词。
- 标题与正文同时命中。
- 英文和数字混合内容。
- 部分匹配。
- 相似拼写或错别字（若选择支持模糊检索）。
- 空字符串、超长输入和特殊字符。

### 9.2 正确性要求

- 搜索必须限制当前 workspace。
- 搜索分页和排序稳定。
- 不允许 SQL 注入或任意排序字段注入。
- 记录命中率/召回样例与查询延迟。
- 若 PostgreSQL 当前方案无法满足中文需求，先调整搜索实现方案，再开放为正式验收功能。

## 10. 前端单元与 E2E 测试

### 10.1 Vitest

覆盖：

- 登录表单校验。
- Pinia 用户和工作区状态。
- 路由守卫。
- Axios 401 刷新及失败处理。
- 看板任务排序与乐观更新逻辑。
- WebSocket 事件映射与通知计数。
- 空状态、错误状态及权限不足展示。

### 10.2 Playwright 核心场景

1. 用户注册并登录。
2. 创建工作区。
3. 创建项目。
4. 邀请另一名用户并接受邀请。
5. 创建任务并指派给成员。
6. 在看板中拖动任务。
7. 另一成员实时看到任务更新。
8. 在任务中发表评论。
9. 创建并搜索 Markdown 文档。
10. 查看任务历史和审计记录。
11. 使用 VIEWER 尝试编辑，验证 UI 与后端均正确阻止。

本地运行：

```bash
cd teamflow-web
# Chromium 已安装到 D:\TestTools\playwright-browsers；新终端需设置（或写入用户环境变量）
# PowerShell: $env:PLAYWRIGHT_BROWSERS_PATH = "D:\TestTools\playwright-browsers"
npm run test:e2e
```

- 本地使用 `dev` profile 与 dev 数据库，测试数据使用唯一邮箱/名称并在结束时软删除工作区，不连接生产库；E2E 已拆为 `core-flow`、`documents`、`notifications`、`permissions`、`smoke`、`ux` 六个文件共 15 条；
- 所有创建资源的测试使用 `e2e/support.ts` 的 cleanup fixture，在 `try/finally` 中通过 API 软删除工作区；Playwright 启动后端时提高认证限流阈值，避免连续重跑误触 429。MVP 无账号删除接口，因此唯一 E2E 账号保留在开发库但不会复用或与工作区残留混淆；
- CI 的 `e2e` job 使用独立 `postgres:17` 服务容器与带密码的 Redis 容器，自动安装 Chromium；
- 测试优先使用角色/文本定位；`.el-dialog` 等 Element Plus 内部 class 仅在无稳定角色可用时使用；
- 拖拽使用 Playwright `dragTo` 真实鼠标操作，不再手工 `dispatchEvent`。

## 11. 性能测试

### 11.1 建议基准场景

| 项目 | 基准目标 |
|---|---|
| 任务数据 | 约 10,000 条 |
| 文档数据 | 约 10,000 篇 |
| 并发虚拟用户 | 20 |
| 稳定运行窗口 | 5 分钟 |
| 指标 | P50、P95、P99、RPS、错误率、CPU、内存 |

初步性能目标：

- 任务列表接口 P95 ≤ 200ms。
- 文档搜索接口 P95 ≤ 300ms。

上述数值是待验证目标，不是已经达到的事实。报告必须记录硬件规格、数据库参数、请求分布、是否预热、缓存命中情况和实际数据规模。若未达到目标，提交查询计划、瓶颈分析及优化前后对比。

### 11.2 k6 场景

- setup 阶段登录 5 个 perf 账号；5 分钟主循环不包含登录/刷新，避免认证限流干扰 API 基线。
- 任务列表/看板加载。
- 任务更新。
- 文档列表与文档搜索。
- 通知列表与未读数量。

压力测试不得在生产环境未经授权执行。

实际执行（H05 隔离复核）：`perf/seed.sql` 生成 10,000 任务 + 10,000 文档；专用 PostgreSQL 17、Redis 7 与后端 8081 进程，`perf/k6/baseline.js` 以 20 VU 运行 5 分钟。k6 退出码 0，`http_req_failed` 阈值通过（0 / 5,904），P95 62.66 ms；规范结果 `perf/k6/result.json`，原始摘要 `perf/k6/result-h05-raw.json`，终端日志 `perf/k6/h05-run.txt`，完整环境、预检与原始旧结果说明见 `docs/PERF_BASELINE.md`。性能证据与功能门禁分开。

## 12. 自动化测试命令

当前仓库命令如下（以 `pom.xml`、Maven Wrapper、`package.json` 实际脚本为准）：

```bash
# 后端全部验证（包含单元与集成测试）
./mvnw verify

# 后端单元覆盖率（coverage profile 排除真实容器测试，输出 target/site/jacoco）
./mvnw -Pcoverage clean verify

# 前端依赖安装
npm ci

# 前端静态检查
npm run lint

# 前端单元测试
npm run test:unit

# 前端核心逻辑覆盖率（阈值 70%，输出 coverage/）
npm run test:coverage

# 前端生产构建
npm run build

# Playwright E2E
$env:PLAYWRIGHT_BROWSERS_PATH = "D:\TestTools\playwright-browsers"   # 仅当前 Windows 本机需要
npm run test:e2e

# k6 性能基线
& "D:\TestTools\k6\k6-v2.4.0-windows-amd64\k6.exe" run --summary-export=perf/k6/result.json perf/k6/baseline.js
```

Windows 环境使用 `mvnw.cmd`，并通过项目文档统一命令说明。

## 13. CI 质量门禁

Pull Request 至少执行：

- 后端编译、单元测试与 Testcontainers/Redis 集成测试；CI 扫描 Surefire 报告，任何跳过都会失败。
- 前端 lint、Vitest 和 build。
- 关键权限测试。
- 数据库迁移验证。
- `e2e` job：独立 PostgreSQL/Redis 容器 + Chromium，运行 Playwright 主流程与账号/审计页面入口。

主分支发布前还应执行核心 Playwright E2E、容器镜像构建和部署健康检查。

## 14. 覆盖率与缺陷处理

- 核心模块行覆盖率目标：≥ 70%，但不能代替关键场景测试。
- 覆盖率报告：后端 `./mvnw -Pcoverage clean verify` 生成 `target/site/jacoco`（默认 verify 不含 JaCoCo，避免 Docker/Testcontainers 与 JVM agent 的退出冲突），前端 `npm run test:coverage` 生成 `coverage/`（text/html/json-summary）；CI 通过独立 job 上传两个 artifact。报告结果以实际产物为准，不以历史截图为证据。
- 前端行覆盖率门槛为 70%，统计范围为 `src/api`、`src/stores`、`src/realtime`、`src/router` 逻辑层；Vue 页面交互由 Playwright E2E 覆盖，不为页面模板行数设置虚假的高覆盖率目标。页面级交互仍必须通过 E2E 与关键路径回归。
- `WorkspaceAccess`、租户隔离、任务状态机、Outbox 和 Refresh Token 必须有专门测试。
- 严重权限或数据泄露问题阻断发布。
- 每个修复缺陷都应增加回归测试。
- 测试失败不得通过跳过测试或降低断言绕过；如需临时跳过，必须说明原因、风险、责任人与移除期限。

### 14.1 审计整改 P2-19 测试覆盖清单（2026-12-14）

| 审计要求 | 自动化证据 | 结果 |
|---|---|---|
| Controller/MockMvc 覆盖 | `AuthControllerValidationTest`（11）、`DocumentControllerRateLimitTest`（2）、`ControllerContractTest`（10，覆盖工作区、成员、邀请、接受邀请、项目、任务、文档、评论、通知、用户、审计 Controller 的校验、分页、状态码与当前主体传递） | 23 个用例通过 |
| 并发与租户隔离 | `AuthWorkspaceIntegrationTest`：`concurrentMoveOnlyOneWriterWins`、`concurrentMovesAndOutboxClaimsStayConsistent`、`taskCreationWaitsForProjectLifecycleLock`、`concurrentOwnershipTransferKeepsExactlyOneOwner`、`concurrentTransferAndMemberRemovalLeavesConsistentOwner` | 通过 |
| 事务回滚 | `AuthWorkspaceIntegrationTest.commentOutboxAndNotificationAreConsistentAndIdempotent` 中回滚评论创建事务，断言评论与 Outbox 均不残留；Outbox 重试用例断言失败后事务外重试 | 通过 |
| CSRF 负例 | `AuthWorkspaceIntegrationTest.authenticationFlowIssuesTokensAndRejectsBadCredentials`：refresh 缺少 `X-XSRF-TOKEN` 返回 403，带有效 token 返回 200；`logoutRevokesRefreshToken` 验证带有效 Bearer+CSRF 的登出返回 204 后旧令牌族失效。带 Authorization 的请求不由浏览器自动附带凭据，不能据此推导缺失 CSRF 的 logout 负例 | 通过（refresh 负例；logout 不宣称 CSRF 负例） |
| WebSocket 移除/失效 | `removedMemberDoesNotReceiveNotificationsAfterReconnect`、`deletingWorkspaceClosesSubscribedWebSockets`、`disablingUserInvalidatesAccessTokenAndClosesSocket` | 通过 |
| 缓存失效 | `MemberRoleCacheTest`（提交后二次删除）、`RedisMemberRoleCacheTest`（真实 Redis 命中/失效/TTL）、`WorkspaceAccessTest`（权限撤销后下一次读取立即生效）；授权路径已改为直接读库，不再以缓存作为授权事实 | 通过 |
| 刷新并发 | `RefreshTokenServiceTest`：并发败者不撤销胜出者、宽限窗口内不误撤销、窗口外旧令牌重放撤销令牌族 | 通过 |
| 前端 http/router/STOMP/组件/安全 | `src/api/http.spec.ts`、`httpSession.spec.ts`、`session.spec.ts`、`errors.spec.ts`、`src/router/guard.spec.ts`、`src/realtime/stomp.spec.ts`、`src/views/AccountView.spec.ts`、`src/stores/notifications.spec.ts`、`src/utils/markdown.spec.ts`、`src/utils/securityHeaders.spec.ts` | 57 个 Vitest 用例通过 |
| E2E 拆分与清理 | `e2e/core-flow.spec.ts`、`e2e/documents.spec.ts`、`e2e/notifications.spec.ts`、`e2e/permissions.spec.ts`、`e2e/smoke.spec.ts`、`e2e/ux.spec.ts`；`e2e/support.ts` 的 cleanup fixture 在测试后 `finally` 中删除工作区 | 15/15 通过 |
| E2E 401/角色/冲突/关联/通知/UX | 单次 401 触发刷新并重试；服务端撤销会话后实时连接失效并回登录；角色调整、VIEWER 只读与审计入口；文档冲突保留草稿并覆盖；任务评论抽屉关联/解除并实时同步另一客户端；通知超过 30 条加载更多、抽屉打开时实时刷新、已读失败提示；搜索/关联文档打开、文档中心实时刷新、404/403、键盘看板与 375/768/1440 响应式 | 通过 |
| 覆盖率报告 | 后端 `./mvnw -Pcoverage clean verify`：200 个单元测试，JaCoCo 行覆盖率 75.82%（1781/2349）；完整 `mvn -B verify` 共 240 tests（含 40 个容器用例）、0 skipped；前端 `npm run test:coverage`：核心逻辑层行覆盖率 80.0%，门槛 70%；CI 上传两个 artifact | 已产出 |
| 容器测试不可跳过 | CI `backend` job 扫描 `target/surefire-reports/*.txt`，出现 `Skipped: [1-9]` 即失败；本次全量 40 个容器用例 40/40 | 通过（CI 配置已更新，未在 GitHub 实跑） |

### 14.2 P3 H01 回归清单（2026-12-14）

| 问题 | 自动化证据 | 结果 |
|---|---|---|
| P3-01 通知类型与评论摘要 | `InvitationServiceTest`、`MemberServiceTest` 验证邀请接受/角色变更写 Outbox；`OutboxPublisherTest` 验证新类型映射与不广播任务 topic；集成用例验证 OWNER/被调角色者接收、操作者不接收、评论通知无 `excerpt`；`databaseConstraintsAndSoftDeleteAreEnforced` 校验数据库 `ck_notification_type` 含全部枚举值；V9 清理历史数据 | 单元/集成通过 |
| P3-02 审计白名单与递归脱敏 | `AuditServiceTest`：action 白名单、未知 action 丢弃、Map/Iterable/数组/POJO 递归、敏感 key 变体、Bearer/凭证值脱敏、字符串截断 | 7 个用例通过 |
| P3-04 删除幂等与失效通知 | 任务/项目/评论/文档 Service 单测覆盖条件删除 0 行返回 404；`NotificationServiceTest` 覆盖已删任务/评论跳过；集成用例覆盖并发双删只一次成功、审计/Outbox 各一条，以及任务删除后待投递 TASK/COMMENT 事件不生成通知 | 单元/集成通过 |
| P3-05 归档项目只读 | `CommentServiceTest`、`DocumentServiceTest` 覆盖归档后评论删除/文档关联返回 409；集成用例覆盖归档/恢复；E2E 覆盖前端归档后隐藏编辑/评论输入/关联入口，恢复后重新可用 | 单元/集成/E2E 通过 |

### 14.3 P3 H02 回归清单（2026-12-14）

| 问题 | 自动化证据 | 结果 |
|---|---|---|
| P3-03 任务排序 | `TaskServiceTest.listSortUsesBusinessRankAndStableIdFallback` 校验默认/priority/status 排序 SQL；集成 `taskSortUsesBusinessOrderAndStableIdWithPagination` 校验并列优先级/状态分页无重复遗漏；默认排序保持 `position ASC, id ASC` | 通过 |
| P3-06 任务-文档关联 | V11 为 `(workspace_id, document_id)` 加索引；`DocumentServiceTest` 校验 link/unlink 仅在影响行数 1 时写审计与 Outbox；集成 `taskDocumentLinkEventsAreBroadcastAndAuditOnlyOnRealChanges` 校验 STOMP 文档事件与重复操作幂等，`associationAndNotificationQueriesUseExpectedIndexes` 校验查询计划；E2E 双客户端实时关联；`task-document-orphan-report.sql` 提供监控 | 通过 |
| P3-07 通知索引与前端 | V11 用户时间/未读部分索引，集成 EXPLAIN 校验；`notifications.spec.ts` 校验分页去重与停止加载；E2E 校验 >30 条可达、抽屉打开时实时刷新、markRead/markAll 失败提示；未读计数来自服务端 | 通过 |
| P3-08 项目 owner 语义 | V10 回填并加非空、用户外键和 `owner_id = created_by` 约束；`databaseConstraintsAndSoftDeleteAreEnforced` 校验 API 创建后 owner/creator 相等，非法 owner（NULL、其他用户、不存在用户）均被数据库拒绝；迁移数 11 | 通过 |
| P3-09 项目缓存边界 | 技术设计第 11 节改为实际 Redis Key 并明确项目缓存不实现、不纳入 MVP；不再把 `cache:project` Key 算作已实现能力 | 文档通过 |

### 14.4 P3 H03 回归清单（2026-12-14）

| 问题 | 自动化证据 | 结果 |
|---|---|---|
| P3-12 BCrypt 字节上限 | `Utf8ByteLength` Bean Validation + 服务层防线；`AuthControllerValidationTest` 覆盖 73 字节 ASCII、多字节超限注册、超限登录、字节内多字节注册；集成 `passwordOverBcryptByteLimitReturns400WithoutInternalDetails` 覆盖真实 HTTP、可注册/登录与不泄露内部异常；`AuthServiceTest` 覆盖服务层早拒绝 | 通过 |
| P3-13 转让契约 | 技术设计 6.2.1/API 3.4/ADR-007 固化原 OWNER 固定 ADMIN、只接受 `userId`、非成员 404、自我转让 409；集成 `ownershipTransferUsesFixedAdminDemotionAndHiddenNonMember` 验证 HTTP 状态、角色、owner 与审计；既有并发转让用例保持通过 | 通过 |
| P3-15 模块边界 | 引入 `archunit-junit5 1.3.0`；`ModuleBoundaryTest` 两条规则：Controller 不访问 Mapper、跨模块 Mapper 只允许 20 条存量清单（历史阶段）；新增依赖会使构建失败。2026-12-15 后续技术债已把 20 条清零，见 14.7 | 2 条规则通过 |
| P3-16 XSS/CSP | `renderMarkdown` 统一 marked + DOMPurify；`markdown.spec.ts` 覆盖 script/onerror/iframe/form/javascript: 链接与安全链接；`securityHeaders.spec.ts` 校验 Nginx CSP、X-Content-Type-Options、X-Frame-Options、Referrer-Policy；文档页只保留一个经统一入口的 `v-html` | 通过 |

### 14.5 P3 H04 回归清单（2026-12-15）

| 问题 | 自动化/对照证据 | 结果 |
|---|---|---|
| P3-10 文档漂移 | 逐项校正：任务历史 API 对已删资源 404、内存 Presence 未实现、CSP 按实际放宽项描述、任务-文档查询路由与完整正文范围、README `mvnw test` 语义、测试计数、登出认证/幂等契约、历史阻塞表、k6 结果待复核提示；API/技术设计/ADR/ER/README/TESTING 同步 | 通过 |
| P3-14 前端体验 | E2E：搜索结果与任务关联文档标题打开文档、文档中心收到其他客户端事件后刷新列表、404/403 页面、键盘 Alt+←/→ 移动任务、375/768/1440px 无页面横向溢出；`ux.spec.ts` 与 permissions/documents 用例通过；前端 57 tests、lint/typecheck/build 通过 | 通过 |
| P3-17 前端分包预算 | Vite/Rolldown 拆分 Element Plus、Vue/Pinia/Router、Markdown vendor；入口 1,117.51 kB → 96.31 kB，Element Plus 989.48 kB vendor chunk；`npm run check:bundle` 校验入口/非 vendor 150 kB、Element Plus 1,000 kB 预算；构建无未知大包告警 | 通过（Element Plus 全量引入保留为后续技术债） |

### 14.6 P3 H05 复核清单（2026-12-15）

| 问题 | 自动化/对照证据 | 结果 |
|---|---|---|
| P3-18 k6 阈值与可重复性 | 隔离数据库 `perfdb_h05`、独立 Redis 6380、独立后端 8081 上重跑 5 分钟 20 VU：5,904 请求 / 0 失败 / 5,892 检查全部通过，k6 退出码 0；k6 v2.4.0 rate 阈值序列化误报由 `normalize-summary.mjs` 按 `value` 重算并在 `result.json.normalization` 留下原始标记；旧 `result-legacy-2026-12-14.json` 保留；默认搜索限流预检的 1 次 429 作为限流噪声证据保留 | 通过 |
| P3-18 E2E 重跑/清理 | 连续两次完整 Playwright 运行均 15/15 通过；每次运行后开发库 `E2E %` 活跃工作区数均为 0；cleanup fixture 使用 try/finally，Playwright 启动配置提高认证限流；唯一测试账号因 MVP 无账号删除接口保留但不复用 | 通过（工作区无活跃残留） |

### 14.7 后续技术债：跨模块 Mapper 依赖清零（2026-12-15）

| 项目 | 自动化/对照证据 | 结果 |
|---|---|---|
| 20 条冻结依赖清零 | 7 个模块 API 接口替换旧依赖；`AuthService`、`CommentService`、`DocumentService`、`InvitationService`、`MemberService`、`NotificationService`、`TaskService`、`UserService`、`WorkspaceService`、`WorkspaceAccess`、`JwtSessionValidator`、`RealtimeSessionJanitor`、`StompAuthInterceptor`、`SearchService` 不再导入其他模块 Mapper；测试同步改为 mock API 接口 | 通过 |
| ArchUnit 边界 | `ModuleBoundaryTest` 删除 20 条例外清单；跨模块 Mapper 依赖、Controller 访问 Mapper 两条规则均为 0 例外 | 通过 |
| MyBatis 扫描边界 | `@MapperScan` 限定 `annotationClass = Mapper.class`，`MyBatisConfigTest` 锁定配置；集成 Spring 上下文加载验证不再出现模块 API 重复 Bean | 通过 |
| 后端回归 | `mvn -B clean verify` 240 tests / 0 failures / 0 errors / 0 skipped；`mvn -Pcoverage clean verify` 200 tests，JaCoCo 75.82%（1781/2349） | 通过 |

## 15. Definition of Done

一个功能只有同时满足以下条件才算完成：

- [ ] 业务规则与验收条件明确。
- [ ] 数据库迁移已提交且可重复验证。
- [ ] API DTO、错误码及 OpenAPI 已更新。
- [ ] 后端实现包含租户与权限校验。
- [ ] 前端交互完成正常、加载、空和错误状态。
- [ ] 单元及相关集成测试通过。
- [ ] 高风险功能有越权、并发或失败场景测试。
- [ ] 日志不泄露敏感信息。
- [ ] 文档已同步更新。
- [ ] CI 通过。

## 16. 最终验收清单

### 用户与权限

- [ ] 注册、登录、登出及 Refresh Token Rotation 正常。
- [ ] 工作区创建、切换、成员邀请与角色管理正常。
- [ ] 跨工作区访问被阻止。
- [ ] VIEWER 写操作被阻止。

### 项目与协作

- [ ] 项目和任务 CRUD 正常。
- [ ] 看板拖拽及排序正常。
- [ ] 任务状态机和乐观锁有效。
- [ ] 评论、通知及实时事件正常。
- [ ] WebSocket 跨工作区订阅被阻止。
- [ ] 删除资源后默认查询不可见；任务历史行保留但 API 返回 404；审计按删除后授权规则可查。

### 文档与工程

- [ ] Markdown 文档 CRUD 正常。
- [ ] 中文搜索通过 POC 语料测试。
- [ ] 审计日志可查询。
- [ ] Outbox 重试及幂等测试通过。
- [ ] Docker Compose 可启动。
- [ ] GitHub Actions 质量门禁通过。
- [ ] 数据库备份及恢复演练通过。
- [ ] 性能数据有可复现测试报告。
