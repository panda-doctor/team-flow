# TeamFlow 测试策略与验收规范（TESTING）

> 文档版本：v1.0  
> 状态：开发基线  
> 更新日期：2026-12-13  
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
| 代码结构检查 | 可选 ArchUnit | 分层依赖与模块边界 |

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

`teamflow-server/src/test/java/com/teamflow/integration/AuthWorkspaceIntegrationTest.java`

| 覆盖点 | 断言 |
|---|---|
| Flyway 空库迁移 | 容器启动后注册即依赖迁移表，失败则测试失败 |
| 认证 | 注册 201、重复邮箱 409、错误密码 401、无 Token 401、`/me` 200 |
| Refresh 轮换与 CSRF | 携带 `XSRF-TOKEN` Cookie 与同名头刷新 200，旧令牌重放 401，令牌族撤销后当前令牌 401 |
| 租户隔离 | 非成员访问工作区 404 |
| 邀请 | 创建 201、接受 200、重复接受 409、MEMBER 邀请 403 |
| 软删除 | 删除工作区 204 后读取 404 |

执行方式与限制：

- 类上使用 `@Testcontainers(disabledWithoutDocker = true)`：**无 Docker 的本地环境自动跳过**（不会创建 Spring 上下文）。
- CI（GitHub Actions Ubuntu runner 自带 Docker）执行 `./mvnw verify` 时会真实运行这两条用例。
- 测试不使用 Redis：限流组件在 Redis 不可用时降级放行，避免引入额外容器依赖。

接口契约层的快速测试（不启动 Spring 容器）见
`src/test/java/com/teamflow/auth/AuthControllerValidationTest.java`，覆盖 DTO 校验与 201/400/409/统一响应结构。

### 5.1 必测用例

- Flyway 在空数据库上完整执行。
- 迁移完成后核心表、约束和索引存在。
- Workspace A 的成员不能读取 Workspace B 任务。
- Workspace A 的用户不能通过伪造路径 ID 修改 Workspace B 项目。
- `workspace_id` 与 `project_id` 不匹配的任务插入被复合外键拒绝。
- 将非本工作区成员设为任务负责人被数据库约束拒绝。
- 评论引用其他工作区任务被拒绝。
- 任务与文档跨工作区关联被拒绝。
- 文档搜索不得返回其他工作区数据。
- 事务失败时任务更新、历史记录、审计和 Outbox 事件保持一致回滚。
- 软删除后默认查询不返回该资源，任务历史与审计记录仍可查询。
- 删除项目级联软删其下任务，任务历史保留且可追溯。
- 移除成员后任务历史与历史 assignee 仍可查询；重新邀请时复用原成员行并清除 `deleted_at`，成员唯一约束仍成立。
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

- 本地使用 `dev` profile 与 dev 数据库，测试数据使用唯一邮箱/名称并在结束时软删除工作区，不连接生产库；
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

- 登录与刷新请求。
- 项目列表分页。
- 任务看板加载。
- 任务更新与移动。
- 文档搜索。
- 通知列表与未读数量。

压力测试不得在生产环境未经授权执行。

实际执行：`perf/seed.sql` 生成 10,000 任务 + 10,000 文档；`perf/k6/baseline.js` 以 20 VU 运行 5 分钟，
结果见 `docs/PERF_BASELINE.md`。阈值 `http_req_failed < 1%`；性能目标只按实测报告，不预置通过线。

## 12. 自动化测试命令

最终命令以仓库 `pom.xml`、Maven Wrapper、`package.json` 中实际脚本为准。建议提供以下脚本别名：

```bash
# 后端全部验证（包含单元与集成测试）
./mvnw verify

# 前端依赖安装
npm ci

# 前端静态检查
npm run lint

# 前端单元测试
npm run test:unit

# 前端生产构建
npm run build

# Playwright E2E
$env:PLAYWRIGHT_BROWSERS_PATH = "D:\TestTools\playwright-browsers"
npm run test:e2e

# k6 性能基线
& "D:\TestTools\k6\k6-v2.4.0-windows-amd64\k6.exe" run --summary-export=perf/k6/result.json perf/k6/baseline.js
```

Windows 环境使用 `mvnw.cmd`，并通过项目文档统一命令说明。

## 13. CI 质量门禁

Pull Request 至少执行：

- 后端编译与单元测试。
- Testcontainers 集成测试（CI 环境支持 Docker 时）。
- 前端 lint、Vitest 和 build。
- 关键权限测试。
- 数据库迁移验证。
- `e2e` job：独立 PostgreSQL/Redis 容器 + Chromium，运行 Playwright 主流程。

主分支发布前还应执行核心 Playwright E2E、容器镜像构建和部署健康检查。

## 14. 覆盖率与缺陷处理

- 核心模块行覆盖率目标：≥ 70%，但不能代替关键场景测试。
- PermissionManager、租户隔离、任务状态机、Outbox 和 Refresh Token 必须有专门测试。
- 严重权限或数据泄露问题阻断发布。
- 每个修复缺陷都应增加回归测试。
- 测试失败不得通过跳过测试或降低断言绕过；如需临时跳过，必须说明原因、风险、责任人与移除期限。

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
- [ ] 删除资源后默认查询不可见，任务历史与审计仍可查。

### 文档与工程

- [ ] Markdown 文档 CRUD 正常。
- [ ] 中文搜索通过 POC 语料测试。
- [ ] 审计日志可查询。
- [ ] Outbox 重试及幂等测试通过。
- [ ] Docker Compose 可启动。
- [ ] GitHub Actions 质量门禁通过。
- [ ] 数据库备份及恢复演练通过。
- [ ] 性能数据有可复现测试报告。
