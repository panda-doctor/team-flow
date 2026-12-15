# TeamFlow 前五周功能完整性、业务闭环、技术实现、安全与自动化测试审查报告

- 审计日期：2026-12-14
- 代码基线：Git `3410a6e`（`main`，审查开始时工作树干净）
- 审计对象：TeamFlow 前五周交付（工程与认证/多租户、项目/任务/看板、评论/通知/Outbox/实时、文档/搜索/审计/Redis、联调/测试）
- 审查方式：逐模块阅读源码、Mapper XML、Flyway SQL、前端、测试与文档；编译与运行非破坏性测试；对当前本机 dev 运行栈执行 Playwright E2E；对成员移除后的 WebSocket 通知路径执行实测复现。
- 审查边界：未修改业务源码、迁移、配置或既有测试；未执行生产数据库操作；未执行 k6、Docker Compose 或 Nginx 部署。本报告是审查期间唯一新增的项目文件。

> 本报告使用“已完成/基本完成/部分完成/未完成/待验证/不适用”判定功能状态，并使用 P0–P3 对问题分级。判定不因存在 Controller、Mapper、页面或测试文件而放宽；必须有真实调用链和可复现证据。

---

## 1. 项目总体结论

### 1.1 明确结论

**前五周开发计划未达到“全部完成、可验收、可交付”的标准。主体功能已经真实落地，但存在 1 项已实测复现的 P0 权限撤销数据泄露、6 项 P1（其中 4 项核心、2 项 W6 部署集成）以及多项 P2 边界与测试缺口。**

- 项目不是空壳工程：后端 130 个主源码 Java 文件、12 个 Controller、52 个端点映射、6 个 Flyway 迁移；前端 9 个视图、3 个 Pinia Store、7 个 API 模块；单元测试、MockMvc 测试、Testcontainers 用例、Playwright E2E 均有真实代码。
- 主要业务链路可以运行：注册/登录、工作区创建与邀请、项目与任务、看板拖拽、评论与通知、文档创建与搜索、审计与角色缓存均已在代码中实现；本机 E2E 主流程 2/2 通过。
- 但以下结论不能成立：
  1. “权限撤销已完全生效”——被移除成员可通过仍有效的账号重连 `/ws`，并继续收到其原工作区任务的实时通知内容（P0-01，已实测）。
  2. “前端认证与后端认证状态一致”——自动刷新只改模块变量、不改 Pinia；失败不清空登录态；WebSocket 令牌不随 REST 刷新同步（P1-01）。
  3. “工作区切换、新建、受邀后立刻可用”——详情页切换不重载数据；已有工作区用户新建/接受邀请后列表不刷新，权限入口消失（P1-02）。
  4. “删除/归档项目后其任务不可访问”——项目生命周期操作与任务写入没有互斥，并发下可留下仍可通过任务接口读取的活跃任务（P1-03）。
  5. “生产配置安全且可直接交付”——默认 profile/JWT 密钥为仓库公开值，部署模板缺 `JWT_SECRET`，Nginx 的 `/ws/` 路由与前端使用的 `/ws` 不一致，转发头未被解析导致认证限流按代理 IP 共享（P1-04～P1-06）。

### 1.2 核心业务是否形成完整闭环

| 闭环 | 结论 | 说明 |
|---|---|---|
| A 用户与工作区（注册→登录→创建→邀请→接受→成员列表） | **基本闭环** | 新用户 E2E 可完成；已有工作区用户新建/受邀存在前端 store 不刷新的缺口（P1-02）。 |
| B 项目与任务（项目→任务→负责人→修改→列表） | **基本闭环** | 后端接口与前端操作真实存在；任务负责人变更审计不完整、成员移除后的存量负责人问题（P2-05、P2-10）；E2E 未覆盖负责人变更. |
| C 看板协作（A 创建→B 查看→A 拖动→B 实时收到→数据一致） | **闭环** | E2E 真实双上下文拖拽与实时更新通过；同列重排误通知、reindex 不升 version 等问题（P2-03、P2-04）。 |
| D 评论与通知（评论→Outbox→通知→已读） | **基本闭环，但安全不闭环** | E2E 验证评论与未读提示；Outbox/通知幂等有代码。P0-01 使被移除成员仍可收到推送；已读操作未做 E2E；Outbox 事务/租约存在可靠性缺口（P2-02）。 |
| E 文档（创建→编辑→关联→搜索→隔离） | **基本闭环** | 文档 CRUD、关联、搜索后端与前端均有；E2E 覆盖创建/搜索，关联与冲突未做 UI E2E；搜索短词性能证据不足（P2-14）。 |
| F 权限安全（角色矩阵、越权、跨租户） | **未完整闭环** | 服务端成员校验和租户过滤真实存在；但存在 P0 推送泄露、P1-03 并发数据、P2-08 撤销残留、P2-12 VIEWER 作者删除，以及 P2-06 缓存窗口，不能判定“越权测试全部通过”。 |

### 1.3 是否具备进入第六周的条件

**判定：修复指定问题后进入第六周。**

- 进入第六周前必须关闭：**P0-01、P1-01、P1-02、P1-03、P1-04**，并在具备 Docker 的环境（CI 或 WSL/Docker）重新执行 12 个 PostgreSQL 集成用例、2 个 Redis 用例，以及前端 E2E。
- 第六周部署工作的首批必须项：**P1-05、P1-06**（Nginx WebSocket 路径/来源、JWT 环境变量、可信转发头），以及与它们关联的 P2-16 限流/代理问题。
- 暂不建议在修复前进行“生产可用”演示或部署验收。本问题集合是局部修复和补充测试，不需要重做架构，因此不是“暂不具备进入条件”的整体性结论。

### 1.4 是否存在阻断性问题

**存在。** P0-01 是已实测的数据泄露：被移除工作区的成员重新连接 WebSocket 后，仍能收到其原工作区新任务的标题、状态和评论摘要。虽然该用户曾是工作区成员且需要有效 Access Token 重连，但这属于权限撤销后未生效，直接违反多租户隔离与“非成员 404”的验收目标，应作为发布阻断问题处理。

### 1.5 最主要的 5 项风险

1. **权限撤销不彻底（P0-01）**：移除成员只关闭当前会话；通知推送使用写入时收件人快照，且推送前不复核成员身份。新事件会持续推送给已移除成员。
2. **前端认证状态分裂（P1-01）**：刷新成功不更新 Pinia、刷新失败不清空 Pinia、并发刷新存在多条通路；WebSocket 继续使用旧 Access Token，会话失效后界面会卡死在“看似已登录”。
3. **工作区上下文不是路由/服务端驱动（P1-02）**：当前工作区列表不更新、详情页只 `onMounted`；切换工作区后展示旧数据，操作请求却打到新工作区 ID，存在误操作风险。
4. **删除/归档与任务写入缺少互斥（P1-03）**：并发下可产生已删/已归档项目下的活跃任务，并绕过项目可见性从任务接口读取。
5. **配置与测试证据不足（P1-04～P1-06、P2-19）**：默认公开 JWT 密钥；部署模板缺少 `JWT_SECRET`；Nginx `/ws/` 不匹配真实端点 `/ws`；代理头未被信任，使认证限流变成全站共享桶；同时 14 个依赖真实容器的用例在本机全部跳过，无法支撑“集成测试已通过”的结论。

---

## 2. 工程现状

### 2.1 实际工程目录

```text
TeamFlow/
├── teamflow-server/      # Spring Boot 4.1.3 / Java 21 后端
│   ├── pom.xml
│   ├── mvnw / mvnw.cmd
│   ├── Dockerfile
│   └── src/main / src/test
├── teamflow-web/         # Vue 3 + TypeScript + Vite 前端
│   ├── package.json / package-lock.json
│   ├── src/{api,stores,views,realtime,router}
│   ├── e2e/
│   └── Dockerfile
├── deploy/               # docker-compose.yml、Nginx、备份/恢复脚本、.env.example
├── docs/                 # 设计、API、部署、测试、ADR、进度等
├── perf/                 # seed.sql、k6 场景与历史 result.json
├── .github/workflows/    # CI（backend/frontend/e2e）
└── README.md
```

前端 `src/` 下**不存在 `components/` 目录**，视图为单文件组件；`App.vue` 承载顶栏和通知抽屉。该结构可以运行，但组件复用与可维护性不足。

### 2.2 前后端技术栈（以实际构建依赖为准）

| 项目 | 实际值 | 证据 |
|---|---|---|
| Java | 21 | `teamflow-server/pom.xml`，Maven 运行时 |
| Spring Boot | 4.1.3 | `pom.xml` 父 POM |
| Spring Security | 7.1.3 | Maven dependency tree / BOM |
| Spring Framework | 7.0.11 | Maven dependency tree |
| MyBatis | `mybatis-spring-boot-starter` 4.1.0 | `pom.xml` |
| Flyway | 12.4.0 | `spring-boot-starter-flyway` + PostgreSQL 模块 |
| PostgreSQL | 17（本机 WSL 容器 pg17） | compose、本机运行环境 |
| Redis | 7.4.12（本机 WSL 容器 redis7） | 健康检查 |
| Springdoc | 3.3.0 | `pom.xml` |
| Testcontainers | 2.0.5 | `pom.xml` |
| Vue / Vite / TypeScript | Vue 3.5.x / Vite 8.4.2 / TypeScript 5.9 | `teamflow-web/package.json` 与构建输出 |
| Pinia / Element Plus / Axios | Pinia 3.x / Element Plus 2.14.x / Axios 1.22.x | `package.json` |
| 测试 | Vitest 5.1.2、Playwright 1.66.x、JUnit 5、Mockito、MockMvc | `package.json`、`pom.xml` |

未发现技术版本与设计基线不符；Spring Security 版本由 Boot BOM 统一管理。未采用 k6 以外的性能框架；本报告不修改任何版本。

### 2.3 已识别业务模块

后端包模块（按代码实际存在）：

```text
auth / user / workspace / member / invitation / project / task / comment /
notification / outbox / realtime / document / search / audit / common / config / domain
```

前端模块：`api`、`stores`（auth/workspace/notifications）、`views`（登录、注册、工作区列表/详情、项目列表/详情看板、文档、搜索、邀请接受、通知抽屉）、`realtime`（STOMP）、`router`。没有会话管理、审计日志、个人资料、工作区编辑页面。

### 2.4 数据库迁移与核心表

- Flyway 迁移 6 个：`V1__init.sql`、`V2__workspace_single_owner.sql`、`V3__project_task_list_indexes.sql`、`V4__document_search_indexes.sql`、`V5__document_version.sql`、`V6__drop_unused_search_index.sql`。
- 业务表 14 张：`users`、`workspaces`、`workspace_members`、`workspace_invitations`、`refresh_sessions`、`projects`、`tasks`、`task_history`、`comments`、`documents`、`task_documents`、`notifications`、`audit_logs`、`outbox_events`；本机 `public` schema 另有 `flyway_schema_history`，共 15 张表。
- 本机 PostgreSQL 只读查询：`flyway_schema_history` 中 6 条迁移全部成功；`uk_invitation_pending`、`uk_workspace_single_owner`、`uk_notification_user_event`、`fk_task_project_workspace`、`fk_task_assignee_workspace_member` 等约束存在；`idx_notification_unread` 存在但字段为 `(workspace_id, user_id, created_at)`，与通知查询只按 `user_id` 过滤不匹配（见数据库审查）。

### 2.5 自动化测试数量与执行结果

| 类别 | 数量 | 本次执行 |
|---|---:|---|
| 后端 Java 测试文件 | 29 | 全部编译 |
| 后端 JUnit 用例 | 137 | **123 通过，14 跳过，0 失败/错误**（`Tests run: 137, Failures: 0, Errors: 0, Skipped: 14`） |
| PostgreSQL Testcontainers 用例 | 12 | **本机全部跳过（无 Docker）** |
| Redis Testcontainers 用例 | 2 | **本机全部跳过（无 Docker）** |
| 前端 Vitest 用例 | 21（7 个 spec 文件） | **21 通过** |
| Playwright E2E | 2 | **2 通过**（本机 dev 栈） |
| 前端 typecheck / lint / production build | 3 项 | **全部通过** |
| 覆盖率报告 | 未配置 JaCoCo | **无法给出覆盖率** |

实际命令与结果见第 9 节。机器上**没有 Docker**，Testcontainers 用例在 Maven 日志中明确显示 `Could not find a valid Docker environment`；不能把“用例存在”或“CI 配置存在”当作本次已通过。

### 2.6 当前构建状态与审查限制

- 后端：`.\mvnw.cmd -B test` → `BUILD SUCCESS`，退出码 0；`mvn verify` 未执行，未打包。
- 前端：`npm run typecheck` 退出码 0；`npm run lint` 退出码 0；`npm run build` 成功；`npm run test:unit` 21/21；`npm run test:e2e` 2/2。
- 未执行：Docker Compose/Nginx、PostgreSQL Testcontainers、Redis Testcontainers、k6、覆盖率统计、生产数据库/备份恢复验证。
- 本机 dev 运行栈：后端 `127.0.0.1:8080` 启动于 17:19，当前源码最后修改 17:19:02；前端 Vite 位于 5173；PostgreSQL 17 与 Redis 7 在 WSL 容器中，健康检查均为 UP。E2E 使用该真实栈，不是 Mock 数据。
- 安全复现：使用临时 Node 脚本在本地 dev 库创建随机测试用户/工作区（未修改项目文件），移除成员 B 后由 B 重连 STOMP，再让用户 A 移动 B 原创建/负责的任务；收到含 `"title":"Secret task title after removal"` 的 `/user/queue/notifications` 帧。测试结束后通过 API 软删工作区。

---

## 3. 功能完整性矩阵

> 说明：状态是本次审查结论，不代表“文件存在即完成”。`P*` 关联第 10 节的问题编号。测试证据仅列本次实际可核对或实际执行的测试；“用例存在但本地跳过”明确标为“用例存在，本地跳过”。

### 3.1 第一周：工程、认证与多租户权限

| 开发阶段 | 功能模块 | 功能点 | 当前状态 | 代码证据 | 测试证据 | 存在问题 |
|---|---|---|---|---|---|---|
| W1 | 工程架构 | 前后端工程、Maven/Vite 构建、Dockerfile 骨架 | 已完成 | `pom.xml`、`package.json`、`vite.config.ts`、两个 Dockerfile | 后端 test 构建、前端 build/typecheck/lint 通过 | 无阻断；前端入口包约 1.11 MB（P3-17） |
| W1 | 工程架构 | Controller→Service→Mapper 分层、模块边界 | 基本完成 | 12 个 Controller 均未注入 Mapper；Service 调用本模块及其他模块 Mapper（TaskService、CommentService、DocumentService、InvitationService 等） | 无架构边界测试 | 跨模块直接访问 Mapper，模块边界耦合（P3-15）；无 ArchUnit |
| W1 | 工程架构 | 统一响应、异常处理、参数校验 | 已完成 | `ApiResponse`、`PageResponse`、`GlobalExceptionHandler`、`SecurityErrorWriter`、DTO `@Valid` | `GlobalExceptionHandlerTest`(8)、`AuthControllerValidationTest`(5)、`TaskRequestValidationTest`(2)、`PageQueryTest` 等通过 | BCrypt 超 72 字节注册会落入 500（P3-12）；CSRF 负例缺失 |
| W1 | 用户认证 | 注册、登录、邮箱归一化、BCrypt、禁用账号拒绝 | 基本完成 | `AuthService`、`AuthController`、`SecurityConfig`、`RegisterRequest`、`LoginRequest` | `AuthServiceTest`(6)、`AuthControllerValidationTest`(5)、E2E 注册/登录通过 | 长多字节密码注册 500（P3-12）；未做邮箱验证（非本阶段明确要求） |
| W1 | 用户认证 | JWT Access Token 生成、HS256、过期校验 | 基本完成 | `AccessTokenService`、`JwtConfig`、`JwtProperties` | `AccessTokenServiceTest`(4)；E2E 登录后访问通过 | 默认/公开 JWT 密钥（P1-04）；无 jti/token version，登出后旧 Token 15 分钟内仍有效（P2-08） |
| W1 | 用户认证 | Refresh Token 轮换、重放检测、并发刷新 | 基本完成 | `RefreshTokenService`、`RefreshSessionMapper`、`SessionRevocationService` | 单测 5 个；PG 集成用例 12 个之一存在，**本地跳过** | 并发刷新竞态会撤销胜出者的新令牌（P2-07）；过期检查未进入 `consume` 条件；前端多通路刷新（P1-01） |
| W1 | 用户认证 | 登出、当前会话撤销、多设备会话管理 | 部分完成 | `AuthController.logout`、`UserController` 会话列表/撤销、`SessionDto` | 无 `UserService` 单测；会话集成用例存在但本地跳过 | 前端无会话页面/API 封装；无“全部撤销”；Access Token 不可撤销；登出不关闭实时会话（P2-08、P2-13） |
| W1 | 用户认证 | Cookie HttpOnly/Secure/SameSite、CSRF 防护 refresh/logout | 基本完成 | `RefreshCookieFactory`、`CookieProperties`、`SecurityConfig`、`AuthController.csrf` | 集成测试有正例（本地跳过）；无 403 负例测试 | `CookieProperties.domain` 未应用；CSRF 本地无实际通过证据；`getRequestURI()` 精确匹配在 context-path 下会失效 |
| W1 | 工作区 | 创建、列表、详情、删除、切换、OWNER 初始化 | 基本完成 | `WorkspaceService`、`WorkspaceMapper`、`WorkspaceController`、`workspaceStore` | `WorkspaceServiceTest`(5)、E2E 创建/进入/删除通过 | 顶栏切换不重载详情；新建/受邀后 store 不刷新导致权限按钮消失（P1-02） |
| W1 | 工作区 | 修改工作区、删除工作区 | 部分完成 | `WorkspaceService.update/delete`、`workspaceUpdate` API 封装存在但前端无调用 | 单测只验证 mapper 调用；E2E 只测删除 | 修改入口未交付；更新/删除无审计；删除不关闭 WebSocket、不清理待投递事件（P1-02、P2-08、P2-10） |
| W1 | 多租户/RBAC | 五种角色、统一权限机制、关键写操作服务端授权 | 基本完成 | `WorkspaceRole`、`WorkspaceAccess`（rank 判定）、各 Service 的 `requireAtLeast/requireMember` | 单测覆盖成员/工作区/邀请/项目/任务/评论/文档；集成角色矩阵用例本地跳过 | 无方法级安全拦截器；权限缓存竞态（P2-06）；VIEWER 作者删除（P2-12） |
| W1 | 多租户/RBAC | `workspace_id` 校验、复合外键、跨租户 404、DTO 可信字段 | 基本完成 | 所有查询带 `workspace_id`；V1 复合外键；DTO 不接收 workspaceId/createdBy | PG 约束用例存在但本地跳过；E2E 非成员/403 部分验证 | 项目生命周期与任务写入竞态（P1-03）；复合外键不阻止软删成员作为 assignee（P2-05） |
| W1 | 多租户/RBAC | 权限缓存包含租户维度、变更后失效 | 基本完成 | `MemberRoleCache` Key `tf:member-role:{workspaceId}:{userId}`；`evictAfterCommit` | `MemberRoleCacheTest`(1)、Redis 2 个用例本地跳过 | Redis 失效失败被吞；DB 读后回填可覆盖 afterCommit 删除，旧角色最长 60s（P2-06） |
| W1 | 成员/邀请 | 查询成员、改角色、移除成员 | 基本完成 | `MemberService`、`WorkspaceMemberMapper` | `MemberServiceTest`(8)；无 Redis 的集成用例本地跳过 | 移除后不清任务负责人；不关闭工作区维度所有会话；OWNER 转让并发一致性问题（P2-05、P2-11） |
| W1 | 成员/邀请 | 创建/撤销/接受邀请、过期、哈希、一次性、邮箱匹配 | 基本完成 | `InvitationService`、`InvitationMapper`、`Tokens.sha256Hex` | `InvitationServiceTest`(8)；PG 邀请用例本地跳过 | 过期邀请永久占用 pending 唯一约束，重邀 409（P2-01）；Token 在 URL 路径并进入 Nginx 访问日志（P2-09） |
| W1 | 成员/邀请 | OWNER 唯一性、OWNER 转让、ADMIN 不得授予 OWNER | 基本完成 | V2 部分唯一索引；`MemberService.changeRole` 拒绝 OWNER；`WorkspaceService.transferOwnership` 同事务更新 owner_id 与角色 | `WorkspaceServiceTest`、`MemberServiceTest`；真实并发用例缺失 | 转让/移除/改角色无行锁与影响行数校验，并发可造成无活动 OWNER 或 owner_id 不一致（P2-11）；转让接口只能固定降为 ADMIN（P3-13） |

### 3.2 第二周：项目、任务与看板

| 开发阶段 | 功能模块 | 功能点 | 当前状态 | 代码证据 | 测试证据 | 存在问题 |
|---|---|---|---|---|---|---|
| W2 | 项目管理 | 创建、查询、分页、修改、删除、状态、归档 | 基本完成 | `ProjectService`、`ProjectMapper`、`ProjectListView` | `ProjectServiceTest`(5)、E2E 创建项目/归档/删除 API 通过 | 删除/归档与任务写入无互斥（P1-03）；工作区更新/删除/项目审计缺口；项目 owner 固定创建者且无 FK/变更入口（P3-08） |
| W2 | 项目管理 | 项目与工作区关联、项目级权限、枚举一致性 | 基本完成 | `WorkspaceAccess.requireAtLeast(MANAGER)`、V1 `ck_project_status`、`ProjectStatus`、前端下拉 | 角色矩阵集成用例本地跳过；E2E VIEWER 禁写部分验证 | 归档项目仍允许任务-文档关联/评论删除（P3-05）；无项目 owner 变更验证 |
| W2 | 任务管理 | 创建、详情、分页、修改、删除、负责人、优先级、截止日、描述、状态 | 基本完成 | `TaskService`、`TaskController`、`TaskMapper`、前端看板弹窗 | `TaskServiceTest`(9)、`TaskRequestValidationTest`(2)、E2E 创建任务/拖拽通过 | 负责人被移除后存量任务 PUT 长期 400（P2-05）；自定义排序不稳定（P3-03）；任务删除历史不可通过接口追溯，与 TESTING 的“可追溯”表述不一致（P3-10） |
| W2 | 任务管理 | 工作区隔离、任务所属项目验证、非成员不可见、可信字段 | 基本完成 | Mapper 带 `workspace_id/project_id`；复合外键；`CurrentUser` 从 JWT 取操作者 | 集成约束用例本地跳过；E2E 非成员/403 部分验证 | 非成员分配常规路径 400；DB 层软删成员可被外键接受（P2-05）；项目生命周期并发（P1-03） |
| W2 | 任务管理 | 删除任务后的评论/历史/文档关联处理 | 基本完成 | 任务软删；评论/历史/关联保留并按任务可见性过滤 | 无删除后关联可见性集成断言；E2E 未覆盖 | 待投递 Outbox 仍可能在删除后生成通知（P3-04）；关联长期保留、无清理策略（P3-06） |
| W2 | 任务管理 | TASK 状态机、优先级枚举与前端选项 | 已完成 | `TaskStateMachine`（与设计 7.1 矩阵一致）、`TaskStatus`、`TaskPriority`、V1 CHECK、前端数组 | `TaskStateMachineTest`(4)、`EnumContractTest`(1)、单测覆盖非法转换 | 枚举契约测试只对比硬编码列表，不读取 V1 CHECK；前后端枚举本次一致 |
| W2 | Kanban | 看板加载、五列分列、卡片、任务弹窗、历史抽屉 | 基本完成 | `ProjectDetailView` 五列布局、`listAllTasks` 分页拉取、任务/历史弹窗 | E2E 看板与任务显示通过 | 前端最多拉 50 页（5000 条）后静默截断；归档项目按钮未禁用；无 `dragend`（P3-14） |
| W2 | Kanban | 同列/跨列拖拽、position 持久化、非法转换、失败回滚 | 基本完成 | `moveTo`、`moveTask`、`TaskService.move`、状态机、失败后 `load()` | E2E 真实 `dragTo` 跨列并验证 B 看到移动；单测同列/跨列；集成并发用例本地跳过 | 同列排序误发状态通知（P2-03）；reindex 不增 version（P2-04）；前端不预判状态机、文案混合“冲突/不允许” |
| W2 | 并发控制 | version 乐观锁在 UPDATE WHERE 中、0 行 409 | 基本完成 | `TaskMapper.updateFields/move` 均带 `version = #{expectedVersion}`；`throwVersionConflictOrNotFound` | 单测 mock 0 行；真实 PG 并发同版本 case 存在但本地跳过；本次未独立并发复跑 | 单测无法证明 SQL 条件；updateFields 真实版本冲突未验证；reindex 版本缺口（P2-04） |
| W2 | 并发控制 | advisory lock、跨列锁顺序、锁超时 409、同列并发排序 | 基本完成 | `lockBoard`、`setLockTimeout`、按 key 排序获取；`pg_advisory_xact_lock` 事务级 | 并发 move/claim 集成用例本地跳过；单测只校验调用 | 项目删除/归档不参与锁（P1-03）；锁等待超时用例缺失；重排对同列其他任务无 version 变更 |
| W2 | 任务历史 | 成功状态变更写历史，失败不写 | 基本完成 | `TaskService.move` 只在 `statusChanged` 且 `rows>0` 后插入；历史表保留 | 单测跨列写/同列不写；PG 历史断言存在但本地跳过 | 仅状态历史，不含字段变更；删除后历史接口 404（设计写“保留可追溯”但未明确 API）；`remark` 未使用 |
| W2 | 文档关联 | 任务-文档关联/解除（W4 交互前置） | 基本完成 | `DocumentService.link/unlink`、复合外键、`ON CONFLICT DO NOTHING` | PG 集成关联用例本地跳过；E2E 未覆盖 | 归档项目仍可关联；关联/解除无事件，抽屉不刷新；反向查询无索引（P3-05、P3-06） |

### 3.3 第三周：评论、通知、Outbox 与实时协作

| 开发阶段 | 功能模块 | 功能点 | 当前状态 | 代码证据 | 测试证据 | 存在问题 |
|---|---|---|---|---|---|---|
| W3 | 评论 | 创建、查询、删除、作者身份、任务关联、内容校验 | 基本完成 | `CommentService`、`CommentMapper`、`CommentDto`、`ProjectDetailView` 评论抽屉 | `CommentServiceTest`(6)；PG 评论/Outbox/通知用例本地跳过；E2E 评论通过 | 评论创建/删除未写审计；删除忽略影响行数，并发重复删除会重复 Outbox（P3-04）；归档项目评论删除仍允许（P3-05） |
| W3 | 评论 | 评论工作区归属、权限、软删占位、分页 | 基本完成 | `findActive` 带 workspace/task；非成员 404；作者或 ADMIN+ 删除；占位文案 | 单测 6 个；E2E 删除后占位由集成用例验证（本地跳过） | VIEWER 历史作者可删除（P2-12）；归档项目前端仍显示评论输入框（P3-14） |
| W3 | 通知 | 通知列表、未读数量、单条/全部已读、用户隔离 | 基本完成 | `NotificationService`、`NotificationMapper`、`NotificationController`、重复用户隔离 | `NotificationServiceTest`(2)；PG 越权标记已读用例本地跳过 | 前端只取 30 条无分页；通知索引与查询不匹配；实时事件只刷新未读数，不刷新已打开列表（P3-07） |
| W3 | 通知 | 业务触发、通知类型、幂等、失效成员 | 部分完成 | `notifications` 唯一约束；`NotificationService` 插入前复核成员；生产者仅覆盖 COMMENT/TASK | 单测覆盖通知创建/失效成员（部分）；无同事件重投递真正验证；`INVITATION_ACCEPTED`/`MEMBER_ROLE_CHANGED` 无生产者 | 推送路径不复核成员（P0-01）；同列排序误报（P2-03）；删除评论后历史通知保留原文摘要（P3-01）；两类枚举为死值（P3-01） |
| W3 | Outbox | 业务写入与 Outbox 同事务、回滚、eventId 唯一 | 基本完成 | `OutboxService.append` 在 `@Transactional` 业务方法中调用；`uk_outbox_event_id`；V1 表 | 注释/回滚集成用例存在但本地跳过；单元无真实事务测试 | 通知与状态推送在投递事务提交前发出，失败/重试可重复推送（P2-02）；DB 事务异常时 retry 独立事务已有设计 |
| W3 | Outbox | SKIP LOCKED 领取、后台投递、退避、最大重试、DEAD、状态更新 | 基本完成 | `OutboxPublisher`、`OutboxMapper.claimBatch`（真实 `FOR UPDATE SKIP LOCKED`）、5 次退避 | `OutboxPublisherTest`(2)；PG 失败重试/并发 claim 用例本地跳过 | 租约无 fencing，过期重领会重复处理、markRetry 可覆盖已 PUBLISHED（P2-02）；DEAD 无查询/重投/错误原因（P2-02） |
| W3 | Outbox | 消费端幂等、同一 eventId 不产生重复通知 | 基本完成 | DB 唯一 `(user_id, source_event_id)` + `ON CONFLICT DO NOTHING`；通知接收者去重 | 通知唯一约束集成断言存在但本地跳过；测试“重复投递”在事件已 PUBLISHED 后调用 publisher，未真正重投 | 幂等只覆盖通知持久化，不覆盖 STOMP 推送（P2-02）；推送路径不验证成员（P0-01） |
| W3 | WebSocket | 连接、STOMP CONNECT、JWT 验证、Principal、会话注册 | 基本完成 | `/ws`、`StompAuthInterceptor`、`WebSocketConfig`、`JwtDecoder` | `StompAuthInterceptorTest`(7)；STOMP 集成用例本地跳过；E2E 实时看板通过 | 无过期/无效 token 的真实集成测试；前端 CONNECT 失败（ERROR 非 1008）不刷新 token（P1-01、P3-14） |
| W3 | WebSocket | SUBSCRIBE 权限、工作区 Topic 隔离、用户队列 | 基本完成 | 每次 SUBSCRIBE 查 `findActive(workspaceId,userId)`；`/user/**` 需认证 | 单测覆盖非成员拒绝；集成跨租户/用户队列用例本地跳过 | `/user/queue/notifications` 只要求认证，被移除成员重连后仍可订阅；P0-01 使其能收到工作区数据 |
| W3 | WebSocket | SEND 目的地白名单、禁止广播、断开、移除成员关闭会话、过期巡检 | 基本完成 | SEND 仅 `/app/**`；SEND 无业务 `@MessageMapping`；成员移除 `closeUserSessions`；60s 巡检 | 单测/集成用例存在但集成本地跳过；本次 P0 复现证明移除后重连不受限 | 工作区删除不关闭会话；登出/会话撤销不关闭；SEND 仅前缀白名单（P2-08、P3-14）；过期 token 在巡检前最多可多活约 60s |
| W3 | 前端实时 | STOMP 客户端、重连、REST 快照恢复、通知徽标、评论/任务更新 | 部分完成 | `stomp.ts`、`App.vue`、`ProjectDetailView` 事件订阅与 300ms 合并刷新 | E2E 验证任务/评论实时；无 STOMP 单测、无重连自动化 | REST 刷新不更新 Pinia，STOMP token 不随刷新同步；文档中心不消费 `/documents`；通知抽屉打开时不刷新列表（P1-01、P3-07、P3-14） |

### 3.4 第四周：文档、搜索、审计与 Redis

| 开发阶段 | 功能模块 | 功能点 | 当前状态 | 代码证据 | 测试证据 | 存在问题 |
|---|---|---|---|---|---|---|
| W4 | 文档 | 创建、查询、分页、详情、修改、删除、版本乐观锁 | 基本完成 | `DocumentService`、`DocumentMapper`、`DocumentController`、V5 version | `DocumentServiceTest`(8)；PG 文档用例本地跳过；E2E 创建/搜索通过 | 前端文档删除按钮对所有非 VIEWER 显示，但后端只允许作者或 MANAGER+（P2-12）；保存 409 直接丢弃本地草稿（P2-18）；列表加载完整正文（P2-15） |
| W4 | 文档 | 文档权限、工作区隔离、Markdown 渲染 XSS | 基本完成 | 成员可读、MEMBER+ 写、作者/MANAGER 删除；所有查询带 workspace；前端 `marked + DOMPurify` | 后端权限单测；无恶意 Markdown/XSS 测试；无 CSP | VIEWER 作者删除（P2-12）；防 XSS 仅在前端渲染点，缺少回归与 CSP（P3-16） |
| W4 | 文档 | 任务关联/解除、关联任务查询、删除后处理 | 基本完成 | `task_documents` 复合外键；`link/unlink`；查询过滤软删；主键幂等 | PG 关联用例本地跳过；E2E 未覆盖 UI 关联 | 按设计保留软删关联，但无清理策略；反向查询缺 `(workspace_id, document_id)` 索引；link/unlink 无 Outbox（P3-06） |
| W4 | 搜索 | 标题/正文、工作区分页、排序、中文/英文/数字、特殊字符、空查询、SQL 注入 | 基本完成 | `SearchService`、`ILIKE` + `pg_trgm`、转义 `%/_/\\`、长度 1–100、参数化 SQL | `SearchServiceTest`(3)；PG 搜索用例本地跳过；E2E 中文 5 字搜索通过；POC 文档记录 | 1–2 字中文无法利用 trigram；现有 EXPLAIN 仅顺序扫描；GIN 是否命中无自动化证据（P2-14） |
| W4 | 搜索 | 搜索 SQL/索引匹配、性能证据、中文方案真实性 | 基本完成 | V4 GIN trigram；V6 删除未用 FTS；`SEARCH_POC.md`；`PERF_BASELINE.md` | 未执行真实 PG 搜索测试；k6 未重跑；10k 文档计划是 Seq Scan | 设计文档仍描述“全文 GIN 表达式”；短词无性能保证；`idx_document_*_trgm` 无 workspace 局部化（P2-14、P3-10） |
| W4 | 审计 | 操作者、workspace、动作、资源、changes、TraceId、同事务写入 | 基本完成 | `AuditService`、`AuditLogMapper`、`TraceIds`、各 Service @Transactional 调用 | `AuditServiceTest`(4)；集成审计/脱敏用例本地跳过 | 工作区创建/更新/删除和邀请创建未审计；任务更新只记 title/assignee，无旧值/priority/dueDate（P2-10） |
| W4 | 审计 | 敏感字段过滤、查询权限、审计只读 | 基本完成 | `FORBIDDEN_KEYS` 递归过滤；OWNER/ADMIN 查询 | 单测覆盖顶层/嵌套敏感 key；无数组/Set；无 403 实际测试 | 注释称“白名单”实为黑名单；仅过滤 Map/List；更多敏感 key 未覆盖（P3-02） |
| W4 | 审计 | 审计日志查询接口、工作区删除后审计可查 | 部分完成 | `AuditLogController` 仅活跃工作区 + ADMIN；V1 表注释称软删后审计保留可查 | 无删除后查询测试；E2E 审计 API 通过；前端无页面 | 工作区软删后 `requireWorkspace` 返回 404，审计无法通过 API 查询（P2-10）；前端无审计页面（P2-13） |
| W4 | Redis | 权限缓存实际使用、租户 Key、TTL、afterCommit 失效、降级 | 基本完成 | `MemberRoleCache` 被 `WorkspaceAccess` 实际调用；TTL 60s；异常回源 DB | `MemberRoleCacheTest`(1)；Redis Testcontainers 2 个用例本地跳过 | 失效异常被吞；旧数据回填竞态（P2-06） |
| W4 | Redis | 项目缓存 | 未实现 | 全库无项目缓存类/调用；仅设计建议 Key | 无 | 设计列出 `cache:project:{workspaceId}:{projectId}`，实际未落地（P3-09）；不属于阻断 |
| W4 | Redis/限流 | 登录/注册/刷新/搜索限流、429、Retry-After | 基本完成 | `AuthController.limit`（5/10/30 次每分钟/IP）、`DocumentController` 搜索（60 次每分钟/用户）、`RateLimitService` | `AuthControllerValidationTest` mock 限流；`DocumentControllerRateLimitTest` mock；无 Redis 真实限流测试 | `INCR + EXPIRE` 非原子，TTL 丢失会永久 429；Redis 故障 fail-open（P2-16）；代理 IP 共享（P1-06） |
| W4 | Redis | Redis 不可用降级 | 基本完成 | 缓存异常返回空→DB；限流异常放行；2s timeout | 集成测试把 Redis 指向不可达端口（但本地跳过） | 每请求同步等待超时、无限流/无熔断、缓存只读降级（P2-16） |
| W4 | 文档前端 | 文档列表、编辑、预览、版本冲突、关联文档入口 | 部分完成 | `DocumentsView`、`ProjectDetailView` 抽屉 | E2E 创建/搜索通过；无关联/冲突/删除 E2E | 文档中心不消费 `/documents` 事件；任务抽屉关联文档不可打开；搜索/关联结果不可点击（P3-14） |

### 3.5 第五周：联调、测试与质量验证

| 开发阶段 | 功能模块 | 功能点 | 当前状态 | 代码证据 | 测试证据 | 存在问题 |
|---|---|---|---|---|---|---|
| W5 | 前后端联调 | 每个页面连接真实 API，无 Mock/硬编码页面 | 基本完成 | 9 个视图均导入 `@/api/*`，无静态业务数据；统一 `http.ts`/baseURL | E2E 使用真实后端通过；静态检查未发现 mock 页面 | 会话管理、审计、个人资料、工作区编辑无页面（P2-13） |
| W5 | 前后端联调 | Token 携带、401 刷新、Refresh Token 处理 | 部分完成 | `http.ts` 请求注入、响应 401 单飞；`auth.ts` bootstrap/refreshSession | Vitest 无 `http.ts` 测试；E2E 未覆盖 401；静态发现 Pinia 不同步 | 刷新成功不改 Pinia、失败不清 store；与其他刷新通路并发导致令牌族撤销（P1-01、P2-07） |
| W5 | 前后端联调 | 403/404/409/429 处理、分页/DTO 一致、状态同步 | 部分完成 | DTO 字段/路径基本一致；409 任务/文档部分处理；错误文案多为硬编码 | API spec 21 个只 mock HTTP；无 403/404/429 测试 | 统一错误映射缺失；文档 409 丢草稿；搜索/工作区上下文不同步（P1-02、P2-17、P2-18） |
| W5 | 前后端联调 | WebSocket 事件触发实际页面更新 | 部分完成 | 项目详情任务/评论刷新；通知刷新未读；文档事件只在抽屉；`/documents` 中心不订阅 | E2E 任务/评论/通知通过；无重连/过期 Token 测试 | 认证刷新不同步、重连只处理 1008、工作区切换后订阅上下文、文档中心不刷新（P1-01、P3-07、P3-14） |
| W5 | 后端测试 | JUnit 单元、Service 测试、Controller/MockMvc 测试 | 基本完成 | 29 个测试类；Controller 级仅 `AuthControllerValidationTest`、`DocumentControllerRateLimitTest` | 123 个本地 JUnit 通过 | Controller 覆盖仅少量；无真实 Redis/限流测试；Mockito 过重；覆盖率无报告（P2-19） |
| W5 | 后端测试 | PostgreSQL Testcontainers、Flyway 空库、租户/RBAC/乐观锁/Outbox/WS | 待验证 | `AuthWorkspaceIntegrationTest` 12 个方法 | **本地 12 个全部跳过**（Docker 不可用）；CI 配置存在但本次未运行 | 不能据本次结果宣称集成通过；见 9 节 |
| W5 | 后端测试 | Redis Testcontainers | 待验证 | `RedisMemberRoleCacheTest` 2 个方法 | **本地 2 个全部跳过** | 缓存命中/失效/TTL 未在真实 Redis 上验证 |
| W5 | 前端测试 | Vitest 组件/Store/路由守卫/拦截器/看板/STOMP | 部分完成 | 21 个用例，7 个 spec；仅 API/Store | 21/21 通过 | 无组件、router、http 拦截器、STOMP、拖拽、XSS 测试（P2-19） |
| W5 | 前端测试 | Playwright E2E 核心场景 | 基本完成 | `core-flow.spec.ts`（单条长用例）、`smoke.spec.ts` | **2/2 通过**（真实后端+Vite） | 单条超长用例、清理无 try/finally、依赖真实限流；未覆盖 401/角色管理/文档冲突/关联（P3-18） |
| W5 | 性能 | k6 20 VU 5 分钟基线 | 待验证 | `perf/k6/baseline.js`、`docs/PERF_BASELINE.md`、`result.json` | 本次未重跑；历史报告称 P95 82.84ms/0% 失败 | `result.json` 中 `http_req_failed.thresholds.rate<0.01` 为 `false`，与文档“失败率 0%”及门禁通过结论不一致；需重跑；不采信为本次结果（P3-18） |
| W5 | 文档对照 | PROJECT_PLAN / TECHNICAL_DESIGN / API / DEPLOYMENT / TESTING 与实际一致性 | 部分完成 | 大量实现与文档一致；发现多处漂移 | 本次静态对照 | TESTING 写 2 个集成用例实际 12 个；进度记录测试数与实际不符；搜索文档仍称 FTS；缓存 Key 命名不同；转让原 OWNER 角色契约不同（P3-10） |

---

## 4. 业务闭环审查

### 4.1 链路 A：用户与工作区

- **起点**：匿名用户访问 `/register` 或 `/login`。
- **执行过程**：`RegisterView` → `http.post('/auth/register')` → `AuthController.register` → `AuthService.register`（归一化邮箱、BCrypt、UserMapper）→ 自动登录；`WorkspaceListView` 调用 `workspaceService.create`；`InvitationService.create` 生成哈希 token 并返回一次性邀请 token；被邀请者通过 `AcceptInvitationView`/登录回调调用 `InvitationService.accept`；`memberMapper.upsert` 写入成员；`listMembers` 渲染。
- **核心代码**：`AuthService`、`WorkspaceService`（创建事务写 OWNER）、`InvitationService`、`AcceptInvitationView`、`WorkspaceListView`。
- **数据库变化**：`users` 新增一行；`workspaces` + `workspace_members(OWNER)` 同事务新增；`workspace_invitations` 插入，接受后 `accepted_at` 更新，成员行新增或复用并清除 `deleted_at`。
- **前端结果**：新用户全流程 E2E 通过；但是新建/接受邀请后 `workspaceStore` 不刷新，已有工作区用户的 `current` 为 null，项目/文档写按钮被错误隐藏（P1-02）。工作区详情页从顶栏切换时页面数据不重载。
- **测试结果**：E2E 2/2 通过；`AuthServiceTest`/`InvitationServiceTest`/`WorkspaceServiceTest` 单测通过；真实 PG 邀请用例本地跳过。
- **是否闭环**：**基本闭环，存在状态同步缺陷**。
- **缺失环节**：前端 `workspaceStore` 与创建/接受路由的同步；会话管理入口；邀请过期后的重邀可用性。

### 4.2 链路 B：项目与任务

- **起点**：工作区成员进入项目列表。
- **执行过程**：`ProjectListView` → `ProjectController` → `ProjectService`（MANAGER+）→ 项目分页/创建；进入看板 `ProjectDetailView` → `getProject`、`listAllTasks` → 创建 `/tasks` → `TaskService.create`（MEMBER+、负责人成员校验、锁 TODO 列、审计/Outbox）；`updateTask` 全量 PUT + version；列表重新拉取。
- **核心代码**：`ProjectService`、`TaskService`、`ProjectDetailView`、`tasks.ts`。
- **数据库变化**：`projects` 新增/更新/软删；`tasks` 新增/更新/position/version；`task_history` 状态变更；`audit_logs`、`outbox_events` 同事务。
- **前端结果**：E2E 覆盖创建项目、创建任务、看板展示和拖拽；负责人选择器真实加载成员；任务修改 API 封装真实；但负责人被移除后任务编辑会失败。
- **测试结果**：单测通过；E2E 未覆盖负责人变更、版本 409、任务删除；真实 PG 并发版本用例本地跳过。
- **是否闭环**：**基本闭环**。
- **缺失环节**：项目生命周期与任务写入互斥（P1-03）；reindex 版本（P2-04）；负责人移除（P2-05）；项目 owner 固定创建者（P3-08）。

### 4.3 链路 C：看板协作

- **起点**：A、B 两个用户分别登录并打开同一项目看板。
- **执行过程**：A 拖拽 `dragstart` → `moveTask` PATCH → `TaskService.move`（成员+MEMBER、项目活跃、状态机、advisory lock、版本更新、历史/审计/Outbox）→ Outbox 轮询 → `OutboxPublisher` 发 `/topic/workspaces/{id}/tasks` → B 的 `stomp.ts` 订阅 → `ProjectDetailView` 300ms 合并后 `load()` 拉 REST → 任务移动。
- **核心代码**：`ProjectDetailView.moveTo`、`TaskService.move`、`OutboxService`、`OutboxPublisher`、`stomp.ts`。
- **数据库变化**：`tasks.status/position/version`、`task_history`、`audit_logs`、`outbox_events`、恢复后的 `published_at`。
- **前端结果**：E2E 真实双上下文验证跨状态列拖拽后 B 看到任务，2/2 通过；失败时前端 `finally` 重新 `load()`。
- **测试结果**：E2E 通过；单测状态机/移动通过；真实 PG 并发和重排本地跳过。
- **是否闭环**：**主链路闭环**。
- **缺失环节**：同列重排误通知；reindex 不升 version；项目生命周期竞态；超过 5000 任务截断；实时事件负载重复/顺序保证未测试。

### 4.4 链路 D：评论与通知

- **起点**：任务成员在评论抽屉发表评论。
- **执行过程**：`createComment` → `CommentService.create`（MEMBER+、归档项目拒绝、成员校验）→ 评论行 + Outbox 事件（recipients = assignee/creator）同一事务；`OutboxPublisher` 轮询 → `NotificationService.createFromEvent`（唯一键、成员复核）→ `/user/queue/notifications` 推送 → 前端 `notifications.refreshUnread()` → 打开抽屉 → `markRead`。
- **核心代码**：`CommentService`、`CommentController`、`OutboxPublisher`、`NotificationService`、`App.vue`、`ProjectDetailView`。
- **数据库变化**：`comments` 插入/软删；`outbox_events` 更新；`notifications` 按 `(user_id, source_event_id)` 幂等插入；`read_at` 更新。
- **前端结果**：E2E 显示评论文本并验证 A 的通知徽标/通知列表“发表了评论”；但不覆盖“标记已读”和失效成员场景。
- **测试结果**：`CommentServiceTest`/`OutboxPublisherTest`/`NotificationServiceTest` 通过；PG 评论/Outbox/通知集成用例本地跳过；本次 P0 复现确认移除成员仍能收到推送。
- **是否闭环**：**业务基本闭环，安全与可靠性不闭环**。
- **缺失环节**：P0-01 推送收件人复核；Outbox 提交前推送/租约 fencing；通知类型缺失；历史通知访问策略；前端通知分页与实时列表刷新。

### 4.5 链路 E：文档

- **起点**：用户在文档中心新建/选择文档。
- **执行过程**：`DocumentsView` → `createDocument`/`updateDocument`/`getDocument` → `DocumentController` → `DocumentService`（成员可读、MEMBER+ 写、version 条件更新、审计/Outbox）；任务抽屉 `listTaskDocuments`/`link`/`unlink`；`SearchView` → `DocumentController.search`（限流、成员、工作区）→ `SearchService` → `DocumentMapper` ILIKE + trigram 排序；任务文档反向查询。
- **核心代码**：`DocumentService`、`DocumentMapper`、`SearchService`、`DocumentsView`、`SearchView`、`ProjectDetailView` 文档部分。
- **数据库变化**：`documents` 插入/更新/version/软删；`task_documents` 关联/解除；`audit_logs`、`outbox_events`。
- **前端结果**：E2E 创建中文文档并搜索到标题；Markdown 预览使用 `marked + DOMPurify`；但搜索/关联结果不可点击打开，文档中心不实时刷新，关联/冲突无 UI E2E。
- **测试结果**：`DocumentServiceTest`(8)、`SearchServiceTest`(3)、PostgreSQL 文档/关联/搜索用例本地跳过；POC/性能报告不是本次实测。
- **是否闭环**：**基本闭环**。
- **缺失环节**：前端删除权限展示；409 冲突草稿保留；中文短词性能证据；任务关联实时与索引；删除文档历史通知摘要清理。

### 4.6 链路 F：权限安全

- **起点**：不同角色分别登录访问工作区 A/B。
- **执行过程**：JWT 认证 → `WorkspaceAccess.requireMember/requireAtLeast` → 角色缓存/DB 成员 → 各 Service 资源级校验 → Mapper 带 `workspace_id` → 返回 401/403/404/409。邀请只能 ADMIN+，OWNER 不可被授予/移除，只能通过转让产生。
- **核心代码**：`SecurityConfig`、`WorkspaceAccess`、`MemberService`、`InvitationService`、`WorkspaceService`、`StompAuthInterceptor`。
- **数据库变化**：角色变更/移除/转让写成员/工作区行；审计；缓存失效。
- **前端结果**：E2E VIEWER 看不到新建任务按钮，直调 API 403；审计 MEMBER 403；但前端没有按路由/作品级权限状态的一致展示；多工作区上下文错误会导致按钮显示错误。
- **测试结果**：角色/邀请单测通过；PG 集成角色矩阵本地跳过；E2E 2/2 通过；本次 P0 复现成功。
- **是否闭环**：**未完整闭环**。
- **缺失环节**：P0-01 被移除成员提示推送；P1-03 并发父资源；P2-06 缓存；P2-08 残留；P2-12 VIEWER 作者删除；浏览器 E2E 未覆盖完整角色矩阵。

---

## 5. 后端专项审查

### 5.1 Controller

- 12 个 Controller 均通过 Service 完成业务，未发现 Controller 直接注入 Mapper。
- 52 个端点映射覆盖认证、用户、工作区、成员、邀请、项目、任务、评论、文档、搜索、通知、审计；路径与 `docs/API.md` 基本一致。
- 公开端点范围与设计一致：注册、登录、刷新、CSRF、`/ws/**`、健康检查、OpenAPI。其余端点要求已认证。
- 权限没有用 `@PreAuthorize`，而是在 Service 中统一调用 `WorkspaceAccess`/`requireAtLeast`。这能生效，但防御纵深只有一层；Controller 层的路径 ID 校验完全依赖 Service。
- 所有 DTO 使用 Bean Validation；路径变量/查询参数类型不合法由 `GlobalExceptionHandler` 映射为 400。
- 发现的操作者身份始终来自 JWT（`CurrentUser.id`），未发现客户端可伪造 `workspaceId`、`authorId`、`createdBy`、`operatorId` 的 DTO 字段。
- 例外：`P1-04` 默认 JWT 密钥若在错误 profile 下使用，Controller 层的认证本身可被伪造；`P2-08` 登出/撤销会话不使 Access Token 失效。

### 5.2 Service

- 业务实现不是空壳：认证、成员角色规则、状态机、看板锁、搜索、审计、通知、Outbox 都有真实读写在对应 Service 中。
- 缺少设计建议中的 `PermissionManager`，但 `WorkspaceAccess` 是等效的中心化成员/角色判定器；文档建议的 `rbac:ws:*` Key 实际为 `tf:member-role:*`，功能等价、文档不一致。
- 职责边界不够严格：`TaskService` 直接注入 `ProjectMapper`/`WorkspaceMemberMapper`，`CommentService` 注入 `ProjectMapper`/`TaskMapper`，`DocumentService` 注入 `TaskMapper`，`InvitationService` 注入 `UserMapper`/`WorkspaceMemberMapper`，`UserService` 注入 `RefreshSessionMapper`。跨模块验证直接读他模块表，属于技术债（P3-15）。
- 事务边界总体上把业务写入、审计、Outbox 放在同一个 `@Transactional` 方法内；这是正确方向。但 `AuditService.record` 自身没有 `MANDATORY`，依赖调用方约定；`OutboxPublisher` 的投递事务与 STOMP 副作用混在一起（P2-02）。
- 关键业务缺口：
  - 项目生命周期与任务写入没有共同锁（P1-03）；
  - 同列重排仍写 `TASK_STATUS_CHANGED`（P2-03）；
  - reindex 不递增 version（P2-04）；
  - 移除成员不处理负责人（P2-05）；
  - 邀请过期占 pending（P2-01）；
  - 删除影响行数被忽略（P3-04）；
  - 工作区/项目/评论等删除语义和审计覆盖不完整。
- `Viewer` 作者删除文档/评论的问题见 P2-12：Service 先通过 `requireMember`，再允许“作者”分支，未叠加最低写角色。设计文档自身也存在“作者可删”与“VIEWER 只读”的冲突，需要产品裁决。

### 5.3 Domain

- `TaskStateMachine` 的转换矩阵与设计 7.1 完全一致；状态只能通过 `move` 接口变更，不能从 DTO 直接修改。
- 状态、优先级、角色、邀请、通知、Outbox 状态枚举的 Java 值与 V1 CHECK 一致。
- 领域不变量没有下沉为领域对象/数据库约束：
  - `workspaces.owner_id` 与唯一活动 OWNER 的一致性只能靠应用层；
  - OWNER 转让/移除/改角色没有行锁；
  - 任务负责人只允许“活跃成员”的规则只能靠应用层，数据库 FK 对软删成员仍放行；
  - 过期邀请的 pending 状态不是显式领域状态。
- 这并不意味着领域模块是空壳；主要状态机是真实实现，但“多实体不变量”缺数据库/领域保护（P2-05、P2-11、P2-01）。

### 5.4 Mapper / SQL

- 业务 SQL 全部通过参数绑定；排序统一经 `SortWhitelist` 白名单，未发现 SQL 注入。分页 `LIMIT/OFFSET` 有 page/size 校验（size 1–100）。
- 工作区资源查询基本都带 `workspace_id` 与 `deleted_at IS NULL` 过滤；任务-项目、任务-文档等复合外键防跨工作区关联。
- 乐观锁确实参与 SQL：`TaskMapper.updateFields`、`TaskMapper.move` 都有 `AND version = #{expectedVersion}`，成功后 `version = version + 1`；0 行时区分 404/409。`TaskMapper.updatePosition`（reindex）不带版本条件也不递增 version（P2-04）。
- 看板列锁使用真实 `pg_advisory_xact_lock(hashtextextended(...))`；领取使用真实 `FOR UPDATE SKIP LOCKED`；这两项不是“只写了方法名”的空实现。
- 查询/索引不匹配：通知查询只按 `user_id`，索引却是 `(workspace_id,user_id,created_at)`；`task_documents` 无 document 前导索引；搜索索引无 workspace 局部化（P3-06、P3-07、P2-14）。
- 软删除关联行按设计保留；列表/详情/反向查询都在 SQL 或 Service 中过滤已删资源，但关系行会长期积累。
- 重点并发缺陷：
  - 项目删/归档与任务创建是 check-then-act，没有共同锁/可串行化隔离；
  - `SELECT FOR UPDATE SKIP LOCKED` 只保证领取瞬间不重叠，租约过期后无 fencing token；
  - 删除操作在 UPDATE 0 行后仍继续写审计/Outbox。

### 5.5 Entity / DTO

- 对外返回 DTO，未发现 Entity 直接暴露（含 `password_hash`、`content_md` 的限制主要在文档摘要 DTO）。
- `CreateTaskRequest`/`UpdateTaskRequest` 不接收 workspaceId、createdBy、operatorId、ownerId；路径中的 workspace/project 由 Service 校验。
- 项目 owner 由服务端设置，但只能等于创建者；`UpdateProjectRequest` 无 ownerId，`projects.owner_id` 也没有用户外键。
- 任务更新为全量 PUT，priority/version 必填，description/assigneeId/dueDate 用 null 清空；这与 API 文档一致，也是前端提交行为的一部分。
- `UpdateProjectRequest` 必须提供 status；前端编辑项目时回传当前状态。
- 通知 DTO 将 `payload_json` 解析成对象返回；`CommentDto` 对软删评论返回占位文案，不泄露原内容；但通知 payload 本身可能保留评论摘要（P3-01）。
- 文档摘要在 Java 层对完整正文做正则剥离，虽然只返回 160 字，但数据库仍查出全文（P2-15）。

### 5.6 Security

安全代码不是“只靠前端隐藏”：

- 全局 Security Filter Chain 使用无状态 HTTP，除明确公开的端点外全部认证；401/403 使用统一 JSON。
- 密码使用 BCrypt；Access Token 使用 HS256/JWT 解码校验；Refresh Cookie 为 HttpOnly，生产 profile 为 Secure，SameSite Lax；Refresh/Logout 有真实 CSRF 校验。
- Redis 角色缓存只在成员校验/角色检查中使用；数据库是权限事实源（但缓存竞态见 P2-06）。
- 服务端成员校验和租户过滤是真实的；非成员统一 404，角色不足 403。
- 主要安全缺口：P0-01、P1-04（默认密钥）、P1-06（代理头下限流失真）、P2-06、P2-08、P2-09、P2-12、P3-02、P3-11、P3-12。详见第 8 节。

### 5.7 Transaction

- 认证注册/登录/刷新、工作区创建/更新/删除/转让、成员变更/移除、邀请创建/接受/撤销、评论、任务、文档、审计均使用 `@Transactional`；回滚时业务、审计、Outbox 同事务是主要实现。
- 任务 `move` 的锁、版本更新、历史、审计、Outbox 在同一事务内，逻辑顺序正确。
- 但以下事务边界/一致性需要修正：
  - 项目删除/归档与任务创建缺少共同锁（P1-03）；
  - Outbox 在一个事务里 `dispatch`（含 STOMP 推送）再 `markPublished`，提交失败/重试会重复推送（P2-02）；
  - 删除任务/项目/评论/文档不检查 0 行结果（P3-04）；
  - 成员移除与角色缓存失效存在事务提交前读后回填竞态（P2-06）；
  - OWNER 转让多语句无行锁（P2-11）。
- 当前隔离级别是 PostgreSQL 默认 READ COMMITTED，没有针对父资源与子资源写入的显式 Serializable 或行锁协议，因此仅凭“方法有 @Transactional”不能解决所有竞态。

### 5.8 Flyway

- 6 个迁移按版本顺序定义；V4 的 `pg_trgm` 依赖在 `docs/DEPLOYMENT.md` 有部署前置说明；V6 明确删除未使用的 FTS 索引。
- 本机 PostgreSQL 只读查询确认 6 条迁移记录均成功，索引/约束已落地。
- 未发现迁移中写死生产数据、乱序版本或破坏性数据清理。
- 风险：V4 需要数据库扩展创建权限；空库完整迁移用例依赖 Testcontainers，本地未执行；V1 已执行后不能改写，后续修复必须新增 V7+。
- 相关 schema 建议见第 7 节。

### 5.9 Redis

- 权限缓存真实被 `WorkspaceAccess` 调用，Key 含 workspaceId + userId，TTL 60s，角色变更/移除/邀请接受/转让走 `evictAfterCommit`。
- 登录/注册/刷新/搜索限流真实调用 `RateLimitService`，使用 Redis 自增计数，429 和 `Retry-After` 映射存在。
- 没有项目缓存；`cache:project:*` 只出现在设计文档中（P3-09）。不应把 Redis 依赖或配置 Bean 统计为项目缓存已实现。
- 降级策略是“缓存读失败回源 DB、限流失败放行”：业务不死，但权限缓存失效失败和限流 fail-open 会削弱安全与稳定性（P2-06、P2-16）。
- Redis 测试真实存在（2 个 Testcontainers 用例），但本次无 Docker，未执行。

### 5.10 WebSocket / STOMP

- `/ws` 端点 + STOMP CONNECT `Authorization: Bearer`；`JwtDecoder` 真实校验签名/issuer/过期；Principal 建立、session→userId 绑定、SUBSCRIBE 的 workspace membership 检查、SEND 仅 `/app/**` 白名单均真实实现。
- 订阅权限不是“只解析工作区 ID 是否合法”：每次订阅都查 `memberMapper.findActive`；非成员拒绝。
- 用户通知队列只允许已认证用户；Spring 用户目的地会将订阅绑定到当前 Principal。
- 已连接会话注册、成员移除关闭、Token 过期巡检（60s）存在；但工作区删除/登出没有联动关闭（P2-08）。
- 服务端没有业务 `@MessageMapping`，客户端向 `/app/**` 发送目前没有实际业务入口；白名单只做前缀判断（P3-14）。
- 前端重连只对 1008 刷新，CONNECT 的 ERROR 帧不续期；REST 自动刷新不同步 STOMP（P1-01、P3-14）。
- 单实例 Simple Broker 限制与 ADR-016 一致，不属于当前前端五周缺陷，但不能宣称多实例实时一致性。

### 5.11 Outbox

- 业务与事件同事务写入，`eventId` 为 UUID 且唯一；`FOR UPDATE SKIP LOCKED`、后台 `@Scheduled`、失败退避、最大 5 次、DEAD 状态均存在；通知有数据库唯一幂等。
- 可靠性缺口：
  - 领取者租约 30s 但状态更新无 fencing/版本条件，旧 Worker 可把 PUBLISHED 覆盖回 PENDING/DEAD（P2-02）；
  - STOMP 推送发生在投递事务提交前，事务回滚后通知行消失但消息已发出（P2-02）；
  - DEAD 没有查询、重投、错误原因字段或告警出口（P2-02）；
  - 推送幂等只由 DB 通知唯一约束覆盖，不能阻止重复的 STOMP 提示（P0-01、P2-02）。
- 这些是“实现存在但未达到可靠 Outbox”的证据，不是因为没有 Outbox 类。

### 5.12 Audit

- 当前调用点覆盖成员改角色/移除、邀请撤销/接受、项目创建/更新/删除、任务创建/更新/删除/移动、文档创建/更新/删除、任务文档关联/解除、所有权转让等。
- 审计字段包含 workspace、actor、action、resource、changes、traceId；与业务写操作同事务；脱敏为递归 key 过滤。
- 缺口：工作区创建/更新/删除、邀请创建未审计（P2-10）；任务修改不记录旧值/priority/dueDate；删除后工作区审计不可通过 API 查询；无审计前端页面。
- `AuditService` 注释写“白名单”，实际是 7 个关键词的黑名单；Map/List 过滤，不覆盖任意对象/Set/数组（P3-02）。
- 审计写入失败会回滚业务主事务，符合“同事务不丢审计”的方向；但也会把审计表故障放大为全站写操作故障，这是需要接受的设计取舍。

### 5.13 Global Exception Handler

- 业务异常、校验异常、JSON 解析异常、类型转换异常、缺参、锁超时、限流、未知异常均有统一 URI/HTTP 映射；未知异常只返回 traceId，不返回堆栈。
- `RateLimitException` 的 `Retry-After` 存在；401/403 由 SecurityErrorWriter 返回统一 JSON。
- 缺口：BCrypt 超 72 字节触发的 `IllegalArgumentException`、部分数据库唯一/约束异常落到 500（P3-12、P2-11）；CSRF 失败没有负例测试；`AuditService.record` 不强制 MANDATORY。

---

## 6. 前端专项审查

### 6.1 页面完整性

已交付且调用真实 API：登录、注册、工作区列表、工作区详情（成员/邀请/转让/删除）、项目列表、项目详情看板、文档中心、搜索、邀请接受、通知抽屉。

缺失或未入口：

| 功能 | 后端 | 前端 | 结论 |
|---|---|---|---|
| 登录会话列表/撤销（多设备） | 有 | 无 API 封装、无页面、无入口 | P2-13 |
| 审计日志查询 | 有 | 无 API 封装、无页面 | P2-13 |
| 工作区资料编辑 | 有 | `updateWorkspace` 封装存在但全项目无调用 | P2-13 |
| 个人资料修改 | 有 | 无页面/入口 | P2-13 |
| 任务历史（已删/可追溯） | 仅活跃任务接口 | 有活跃任务历史抽屉 | 文档/API 语义需统一 |
| 退出工作区（自助移除） | API 允许非 OWNER 移除自己 | UI 排除本人 | P3-14 |
| 任务关联文档反查 | 有 | 接口未使用 | P3-14 |
| 404/403 页面 | — | 未知路由重定向首页，无权限页面 | P3-14 |

所有页面均调用真实后端 API，未发现 Mock 页面或硬编码业务数据；但“有真实 API 调用”不等于“端到端完成”。

### 6.2 组件复用

- 无 `src/components`；`PageHead`、`ErrorState`、权限按钮、通知项等结构在多个视图中重复；`ProjectDetailView.vue` 单文件 689 行，包含看板、编辑弹窗、历史、评论、文档关联。
- 这是可维护性问题，不是功能缺失。多条页面共享样式/交互却无复用，后续修复认证/权限会更容易遗漏。

### 6.3 API 对接

- `http.ts` 统一 baseURL（`VITE_API_BASE_URL` 默认 `/api`）、withCredentials、超时、Bearer 注入；Access Token 仅在内存，不写 localStorage。
- API 路径、分页字段、DTO 字段与 Controller 基本对齐；`listAllTasks` 按后端上限分页拉取；`listAllComments` 分页拉全量；`workspaceStore` 通过后端列表恢复。
- 前端仍有两条独立刷新通路：拦截器 raw axios 与 `authStore.bootstrap/refreshSession`，不共享单飞；这是 P1-01 的直接原因。
- 未使用 `PUT /users/me`、`GET/DELETE /users/sessions`、审计接口；`GET /documents/{id}/tasks`、`GET /tasks/{id}` 未使用。未使用本身不一定缺陷，但会话/审计属于需求缺口。

### 6.4 Pinia 状态管理

- auth：Access Token/currentUser 仅内存，`initialized` 防止重复 bootstrap；设计方向正确。
- workspace：`currentId` 持久化 localStorage；`current` 由列表查找；`ensureLoaded` 在列表为空时加载；但列表非空且新工作区未加入时 `current` 为 null（P1-02），且没有对路由参数的权威映射。
- notifications：未读/列表刷新；`load()` 固定 30 条；错误路径不处理；实时只刷新未读数。
- 断言：Pinia 不是摆设，但状态来源与路由/服务端存在分裂，测试只覆盖 store 自身，不覆盖组件联动。

### 6.5 路由守卫

- 全局 `beforeEach` 会 bootstrap，未登录重定向 login 并带 redirect；public 路由可访问。
- 没有路由级角色 meta/403 页面；未登录 bootstrap 的 refresh 失败通过 catch 清空并且 initialized 变为 true；后续 guard 使用 Pinia 的 `isAuthenticated`。
- 由于 HTTP 拦截器刷新不更新 Pinia，自动刷新失败后 store 仍可能为已认证，路由守卫会放行受保护页面（P1-01）。未知路由 `redirect: '/'` 会掩盖错误路径（P3-14）。

### 6.6 身份认证

- 登录、注册成功后 applySession；登录控制台错误在 store 中固定为“登录失败，请检查邮箱与密码”，不区分 429/网络/禁用；注册同理。
- 401 刷新逻辑只在 `http.ts` 内部修改模块 token；成功不 `applySession`，失败不 `clear`；登录/注册 401 也会触发刷新；多标签页没有跨标签协调。
- 结论：认证页面可用，认证状态管理不完整，不能判为“前后端认证状态一致”。

### 6.7 工作区切换

- 顶栏选择器只 `select` + `router.push` 到工作区详情；若已在详情页，组件复用，`onMounted(load)` 不重跑，页面显示旧工作区数据，动作按钮请求却使用新 route 参数（P1-02）。
- 新建工作区、接受邀请不刷新 workspaceStore；既有工作区列表非空时，`current` 为空，项目/文档页面角色为 undefined，写按钮被隐藏。
- 项目列表直接深链接不调用 `ensureLoaded/select`；当前工作区上下文不权威。
- 结论：工作区切换是核心已交付页面中的明确功能缺陷。

### 6.8 看板交互

- 五列、卡片、负责人、优先级、截止日期、同列/跨列拖拽、评论/历史/文档抽屉均在。
- `moveTo` 使用目标卡位置计算 targetPosition，成功后/失败后 `finally` 重新 `load()`，具备失败回滚语义；E2E 真实拖拽通过。
- 拖拽未 `dragend` 清除 dragging；归档项目仍显示新建/编辑/评论入口；前端不区分状态机允许的列；任务列表超过 5000 条静默截断；没有多用户同时拖动的本地提示/合并策略（依赖后端 409 后 reload）。
- 任务拖动是真实业务功能，不是静态页面；但并发体验与状态一致性未达到完整。

### 6.9 WebSocket 实时更新

- 连接：`window.location.host + /ws`，CONNECT header 携带 Bearer，重连 3s，心跳 10s，重连后 resubscribe。
- 订阅：用户通知队列 + 当前工作区 tasks/comments/documents；`setRealtimeWorkspace` 会取消并重建订阅。
- 实际消费：项目详情页消费任务/评论/文档（文档仅打开评论抽屉时）；通知只更新未读数；文档中心不订阅；搜索页无实时；通知抽屉打开时不刷新列表。
- 结论：实时是“真实但不完整”，不是只做了连接示例；失效 Token、工作区切换、文档中心是缺口。

### 6.10 错误处理、加载、空、权限不足状态

- 加载：多数页面有 `v-loading`；文档、项目列表、成员/邀请有 loading。
- 空态：项目、任务列、评论、文档、通知有 `el-empty`。
- 权限不足：后端 403，前端多数只显示通用失败文案，不区分 403/404/409/429；部分页面（看板/工作区）遇错直接重定向或返回，用户无法区分网络、无权限和不存在。
- 429 的 `Retry-After`、响应中的 `code/message/traceId` 全部丢弃；这是第五周“403/404/409/429 明确处理”的缺口。
- 实时/请求异常没有全局一致性处理；登录/注册错误提示与服务端错误不映射。

### 6.11 响应式布局与可访问性

- `.page` 最大 960px，而看板五列最小约 1048px，桌面端即可能横向溢出；无 `@media`、无触屏/键盘拖拽方案、无可见 aria 标签。
- 按钮/卡片大量依赖颜色和鼠标拖拽；无焦点管理。属于 P3 体验/可访问性问题。

### 6.12 真实功能与静态展示的区分

- 本次逐文件检查未发现硬编码任务/项目/文档列表或 Mock 适配器；所有页面都会在挂载时发真实请求。
- E2E 使用真实 Spring Boot + PostgreSQL + Redis（本地 dev profile），不是 route interception/mock 数据。
- 因此前端是“真实工程实现但功能/状态不完整”，不是“静态页面伪造完成”。

---

## 7. 数据库审查

### 7.1 表结构与约束现状

- 14 张业务表与设计 5.1 基本一致；一个 `flyway_schema_history`。
- 主键均为自增 identity；用户邮箱、邀请 Token、Outbox eventId 等唯一键存在；枚举字段有 CHECK 约束（角色、项目状态、任务状态/优先级、通知类型、Outbox 状态、用户状态）。
- 多租户完整性：
  - `projects(workspace_id,id)`、`tasks(workspace_id,id)`、`documents(workspace_id,id)` 复合唯一；
  - `tasks` 对项目、负责人使用复合外键；
  - `comments`、`task_history` 对任务使用复合外键；
  - `task_documents` 对任务和文档使用双复合外键；
  - 组件层 SQL 基本都带 workspace 条件。
- 一个已知限制：`workspace_members` 是软删除，复合外键只保证成员行存在，不保证成员仍活跃；数据库仍接受软删成员作为 assignee。应用层常规路径会拒绝（P2-05 描述了删除后的存量问题；P3-15 描述了应用层的跨模块读取）。
- OWNER 一致性只有 `uk_workspace_single_owner` 保证“至多一个”，不保证“至少一个”或与 `workspaces.owner_id` 一致；当前靠应用层，两个独立写路径没有共同锁（P2-11）。

### 7.2 索引

已存在且与设计一致的索引包括 `idx_task_board`、`idx_task_assignee_due`、`idx_comment_task`、`idx_task_history_task`、`idx_document_workspace`、`idx_audit_workspace_time`、`idx_outbox_pending`、`idx_workspace_member_user`、`idx_refresh_session_user`、Trigram GIN 标题/正文索引等。

明确不匹配：

1. `notifications` 索引 `(workspace_id, user_id, created_at) WHERE read_at IS NULL`，实际列表/计数/未读查询只按 `user_id`，且列表按 `created_at DESC, id DESC`。该索引无法有效支持当前查询（P3-07）。
2. `task_documents` 主键 `(task_id, document_id)`，反向查询 `findTaskIdsByDocument` 只按 `document_id`，无法利用主键前导列（P3-06）。
3. `documents` 的 GIN trigram 索引未包含 workspace/deleted 过滤；短查询（1–2 中文字符）无法提取 trigram，可能顺序扫描（P2-14）。
4. `idx_notification_unread` 与任务文档反向查询的索引缺口属于性能/运维问题，不影响正确性，但会在大数据量下暴露。

### 7.3 枚举、字段类型、NULL 与删除策略

- 时间列统一 `TIMESTAMPTZ`；用户状态/项目状态/任务状态等用 VARCHAR + CHECK；没有发现数值魔法值。
- `workspaces.owner_id` 非空且有用户外键；`projects.owner_id` 可为 NULL 且没有用户外键，若产品要求项目 owner 可变/必须有效，则数据库不能兜底（P3-08）。
- `tasks.assignee_id` 允许 NULL；`projects.owner_id` 允许 NULL；`comments` 无 `updated_at`，符合当前设计。
- 软删除资源：workspace/project/task/comment/document/member。查询大多过滤；删除方只做软删除，历史/审计保留。
- 级联软删：
  - 删除项目：项目 + 其任务软删；
  - 删除工作区：项目 + 任务 + 评论 + 文档 + 所有成员软删；
  - 删除任务/文档：不清理评论/历史/文档关联行（设计 5.7 有意保留）。
- 结论：软删策略与设计基本一致，但“删除后的待投递事件/历史通知/关联行”缺少生命周期协调（P3-04、P3-06、P2-10）。

### 7.4 Outbox 与通知幂等

- **已实现**：业务与事件同事务；UUID eventId + 唯一约束；`FOR UPDATE SKIP LOCKED`；失败重试计数、指数退避、5 次后 DEAD；`RETURNING` 状态；`notifications(user_id, source_event_id)` 唯一 + `ON CONFLICT DO NOTHING`；通知前置成员校验。
- **未达到可靠一致**：
  - STOMP 推送发生在投递事务提交之前，不具备“提交后再广播”的语义；
  - 30s 租约无 owner/fencing，旧 Worker 可以覆盖状态；
  - DEAD 无查询/重投/错误原因/告警；
  - 推送幂等只存在于持久化层；
  - 业务事件删除后仍会生成旧任务通知（P3-04）。
- 通知重复消费的数据库唯一键是真实存在且有效的，这一点不应误判为“没有幂等”；但它只覆盖通知记录，不覆盖实时帧和跨用户可见性。

### 7.5 事务边界与迁移可重复性

- 当前依赖 Spring `@Transactional` + PostgreSQL READ COMMITTED；本报告发现的多数竞态不是“没有事务”，而是缺少父资源锁、唯一条件影响行数检查和不可串行化的写顺序。
- Flyway 迁移使用版本号与校验和保证顺序，不允许修改已执行脚本；本次确认本机已执行 6 个迁移，但空库执行依赖 Testcontainers，本地没有实际跑。
- V4 的 `CREATE EXTENSION IF NOT EXISTS pg_trgm` 需要数据库超级用户/预装扩展权限；部署文档已注明，部署前仍应验证。

### 7.6 建议的数据库/迁移修改（未执行）

| 优先级 | 建议 | 建议迁移/实现 | 说明 |
|---|---|---|---|
| 高 | 为通知查询补索引 | `CREATE INDEX ... ON notifications(user_id, created_at DESC, id DESC)`；`... ON notifications(user_id) WHERE read_at IS NULL`；评估是否替换 `idx_notification_unread` | 匹配实际列表/未读查询；先做 EXPLAIN 验证 |
| 高 | 为任务文档反向查询补索引 | `CREATE INDEX ... ON task_documents(workspace_id, document_id)` | `GET /documents/{id}/tasks` 的查询顺序 |
| 高 | Outbox 增加领取者/诊断字段 | 增加 `lease_token UUID`、`last_error TEXT`、必要时 `dead_reason VARCHAR`；`markPublished/markRetry` 带 `status/lease_token` 条件 | 解决租约无 fencing、DEAD 无法排查 |
| 中 | OWNER 一致性保护 | 应用层锁 + 影响行数检查为主；可选数据库触发器/约束防止无活动 OWNER 或 owner_id 不一致 | 单纯普通 CHECK/外键无法表达“至少一个活跃 OWNER + owner_id 对应” |
| 中 | 任务负责人活跃性 | 若采用严格不变量，可在成员移除时清空负责人并加触发器校验 `workspace_members.deleted_at IS NULL`；或明确历史负责人语义 | 需与产品确定“历史负责人可保留”策略 |
| 中 | 邀请过期恢复 | 创建新邀请事务内先把同一 workspace+email 的已过期未撤销邀请标记撤销；或增加显式状态字段 + 定时清理 | 不能在唯一索引谓词中使用 `now()`（非 immutable） |
| 低 | 项目 owner 外键/非空 | 若项目 owner 允许变更，新增用户外键并校验成员关系 | 需要产品先确认 owner 是否等于创建者 |
| 低 | 通知 payload 清理 | 评论软删或文档软删时脱敏/清理历史通知 payload | 取决于产品是否允许保留历史通知 |

以上均为建议，不在本次审查中执行；任何 schema 变更都必须新增 Flyway 版本并补空库/升级验证。

---

## 8. 安全专项审查

### 8.1 安全发现明细

| 编号/等级 | 影响场景 | 相关代码 | 触发条件 | 复现/验证方法 | 修复建议 | 回归测试 |
|---|---|---|---|---|---|---|
| P0-01 | 被移除成员继续收到原工作区任务标题、状态、评论摘要 | `OutboxPublisher` 79–82、108–123；`NotificationService` 55–60；`StompAuthInterceptor` 81–85；`TaskService` 215–226；`CommentService` 77–92 | B 被移除后仍持有有效账号；重连 `/ws` 并订阅用户队列；任务状态变更或评论产生 | 本次已实测：B 被移除→重连→订阅 `/user/queue/notifications`→A 移动 B 原创建/负责任务→B 收到含原任务标题的 MESSAGE 帧 | 推送只发给成员复核通过且真正插入通知的 recipients；将推送移到投递事务提交后；成员移除/删除工作区时关闭并清理相关会话 | 新增“移除成员后重连/延迟事件不收到任何帧”的启动内集成测试；同时验证正常成员仍能收到 |
| P1-01 | 刷新失败后 UI 仍显示已登录、WebSocket 继续使用旧 Token；并发刷新导致整族撤销 | `http.ts` 24–65；`auth.ts` 7–14、69–93；`App.vue` 67–79；`stomp.ts` 95–137；服务器 `RefreshTokenService` 36–54 | Access Token 过期；REST 401 与 WS 过期/关闭同时发生；刷新失败；多标签页 | 代码路径可静态复现；建议用 mock `http` + 并发 401 单测与 E2E 401 模拟验证 | 以 Pinia 为唯一认证状态源；单一刷新协调器；成功后 applySession，失败后 clear + 跳 login；WS 订阅 Pinia token；排除 login/register/csrf/refresh 的 401 刷新 | 401 并发单测、刷新失败清空、成功后 WS 重建、登录 401 不刷新 |
| P1-04 | 使用仓库公开默认密钥可伪造任意 sub 的 HS256 Access Token；缺少 `JWT_SECRET` 的模板导致启动失败或误用 dev | `application.yml` 8–9、66–71；`JwtProperties` 12–15；`application-prod.yml` 12–15；`deploy/.env.example` 全部；`JwtConfig` 31–37 | 以默认/dev profile 且无显式密钥启动；或部署模板漏填 | 读取公开默认值即可静态证明；生产 profile 缺少密钥会启动失败（需在实际 Docker 栈验证） | 移除开发默认密钥或至少在非 dev 禁止默认值；无密钥启动失败；部署模板补 `JWT_SECRET` 与 WS origins；加固启动校验 | “缺密钥启动失败”“默认密钥不能用于 prod”“伪造 token 拒绝”测试 |
| P1-06 | 经 Nginx 后所有用户共用 auth 限流桶，攻击者可全局锁定登录；会话 IP 失真 | `AuthController` 130–136；`ClientInfo` 19–26；`deploy/nginx/default.conf` 15–18；`application.yml` 无转发头策略 | Compose/Nginx 前有多个真实客户端 | 读取 remoteAddr 与 Nginx 配置即可验证；需要 Nginx 栈或注入模拟头测试 | 启用可信代理转发头解析（限制可信来源），按真实客户端 IP 限流并记录 IP；增加按账号维度限流 | 代理头集成测试：不同 IP 不共享桶；伪造头不可信；会话 IP 为客户端地址 |
| P2-06 | 移除/降级后权限缓存窗口内继续授权；Redis 删除失败时更久 | `WorkspaceAccess` 46–59；`MemberRoleCache` 45–75；`MemberService` 66–67、91–92；`WorkspaceService` 109–110 | 读请求缓存 miss 后回填与移除提交竞态，或 Redis delete 失败 | 需真实 Redis 并发测试；当前集成用例把 Redis 指向不可达端口，不覆盖缓存路径 | 安全敏感操作绕过缓存；缓存带成员版本或 tombstone；失效失败直查/降级；TTL 只作最后兜底 | 并发移除/回填、Redis 删除失败、真实 Redis 集成用例 |
| P2-08 | 登出/撤销会话/禁用用户后旧 Access Token 仍有效；工作区删除后旧 WS 订阅仍可能收到事件；历史通知可读 | `AccessTokenService` 26–38；`JwtConfig` 30–37；`AuthService` 84–86；`UserService` 49–54；`WorkspaceService` 80–89；`NotificationMapper` 24–38 | 登出后携带旧 Token；管理员直接禁用数据库账号；删除工作区/移除成员后；查看历史通知 | 用旧 Token 发送请求/查看用户资料或工作区；需要 JWT 不校验数据库状态、通知查询不带成员过滤 | 引入 token version/jti/session 绑定或短时吊销；登出/撤销/禁用联动；工作区删除关闭会话；明确历史通知保留策略并在查询时过滤 | 登出/撤销/禁用后旧 Token 401；删除工作区后 WS 无事件；历史通知访问策略测试 |
| P2-09 | 邀请 Token 出现在 URL 路径，Nginx 访问日志/浏览器历史/Referer 可泄露 | `InvitationAcceptController` 29–30；前端路由 `/invitations/:token/accept`；`deploy/nginx/default.conf` 23–26 未脱敏 | 用户打开邀请链接或调用接受接口 | 访问日志会记录完整 request URI；需要检查 Nginx access log 配置与浏览器历史 | Token 放 POST body/一次性码；禁止/脱敏邀请路径日志；加 Referrer-Policy；限制接受账号 | 日志扫描断言无完整 token；未注册邮箱/未验证邮箱的安全策略测试 |
| P2-11 | OWNER 转让与移除/改角色并发可导致无 OWNER、owner_id 不一致、无法管理 | `WorkspaceService` 95–114；`MemberService` 47–75、77–97；`WorkspaceMemberMapper` 44–52；V2 12–14 | 两个管理员/OWNER 并发操作同一成员；无行锁和条件更新 | 需真实 PostgreSQL 并发集成测试；静态可见 updateRole/softDelete 不检查影响行数 | 统一锁顺序（workspace/member 行锁）；带期望角色/活跃条件的条件更新与 0 行 409；必要时数据库保护 | 并发转让+移除/改角色，断言唯一活跃 OWNER、owner_id 一致、无 500 |
| P2-12 | 降级为 VIEWER 的历史作者仍可删除文档/评论，破坏只读矩阵 | `DocumentService` 102–110；`CommentService` 98–111；`TECHNICAL_DESIGN.md` 421–429 与 387–390 | 成员先创建文档/评论，再被降级为 VIEWER，直接调 DELETE | 使用 MEMBER 创建→降级→DELETE；API 返回 204 | 若严格只读，删除前必须叠加 `MEMBER` 最低写角色；若保留作者策略，修订角色矩阵并补测试 | 降级后删除 403；正常作者删除仍 204；ADMIN/MANAGER 规则不变 |
| P3-11 | 生产公开 Swagger/OpenAPI；任意认证用户可访问 Actuator metrics | `SecurityConfig` 56–62；`application.yml` 45–55；`application-prod.yml` 17–24 | 生产暴露；普通成员访问 `/actuator/metrics` | 匿名/普通用户请求验证；需实际 profiling 配置 | 生产禁用 Swagger 或限制来源；Actuator 独立管理端口/角色限制 | 权限测试/部署 smoke |
| P3-12 | 超过 72 字节的多字节密码注册触发 BCrypt 异常，返回 500 | `RegisterRequest` 11–15；`SecurityConfig` 24–25；`GlobalExceptionHandler` 76–81 | 如 40 个中文字符加字母数字（字符数 <64、字节数 >72） | 本机用 Spring Security 7.1.3 `BCryptPasswordEncoder` 实测：`encode` 抛 `IllegalArgumentException: password cannot be more than 72 bytes`；`matches` 对超长输入返回 false | 按 UTF-8 字节数限制密码并在注册前返回 400；捕获编码异常映射 400 | ASCII 73 字节、多字节超限注册/登录测试 |
| P3-02 | 审计脱敏遗漏新敏感 key，注释与实际策略不符 | `AuditService` 19–27、61–95 | 后续调用点传入 `apiKey`/`credential`/`jwt` 等非黑名单 key | 当前调用点未泄露；可补单测确认缺失 | 按 action 白名单字段；递归覆盖任意结构/值级识别；限制字段长度 | 新敏感 key/数组/嵌套单测；正常审计字段保留 |

### 8.2 已验证的安全控制（避免误判）

- 密码只存 BCrypt 哈希，登录错误统一“邮箱或密码错误”，不回显密码哈希。
- Refresh Token 与邀请 Token 使用高熵随机值并只存 SHA-256；Refresh 轮换、旧令牌重放撤销令牌族在单元和集成用例（后者本地跳过）中有证据。
- Refresh Cookie：`HttpOnly=true`、`Path=/api/auth`、生产 profile `Secure=true`、SameSite Lax；`Set-Cookie` 属性代码明确。
- CSRF：真实 `CookieCsrfTokenRepository`；仅 refresh/logout 要求 CSRF；前端 bootstrap 先 GET `/auth/csrf`，Axios 同源自动携带 XSRF 头。实现是真实有效的，但本次本地没有执行正/负例。
- SQL 注入：全部 Mapper 使用 `#{}`；排序字段经白名单；搜索转义 `%/_/\\`。未发现可直接注入点。
- XSS：文档预览 `marked.parse` 后 `DOMPurify.sanitize`；评论/标题/摘要均使用文本插值，未发现其他 `v-html`/`dangerouslySetInnerHTML`。没有自动化 XSS 回归与 CSP，因此为“已实现但证据不足”。
- IDOR/跨租户：路径 ID 都配合成员的 workspace 校验；非成员统一 404；本次未发现直接跨工作区 REST 读取。P0-01 是权限撤销后的实时通道例外，不是常规 REST IDOR。
- JWT：HS256、issuer 校验、过期校验、密钥至少 32 字节的构造校验存在；无 audience、无 jti、无用户状态校验，不能当作完整会话撤销。
- 日志：未发现密码/Refresh Token 被应用日志输出；但邀请 Token 会进入 Nginx 访问日志；dev profile 的 MyBatis 参数日志可能输出业务数据。
- 五角色：后端角色门槛大致符合矩阵，ADMIN 不能授予/修改 OWNER，OWNER 不可被移除，OWNER 转让为单事务；并发和 VIEWER 作者删除是缺口。

---

## 9. 测试结果

### 9.1 实际执行的命令

```powershell
# 后端
cd D:\Project\TeamFlow\teamflow-server
.\mvnw.cmd -B test

# 前端
cd D:\Project\TeamFlow\teamflow-web
npm run typecheck
npm run lint
npm run test:unit
npm run build
$env:PLAYWRIGHT_BROWSERS_PATH = 'D:\TestTools\playwright-browsers'
npm run test:e2e -- --reporter=list
```

本机安全复现使用临时 Node 脚本（不在仓库中），步骤：注册并登录 A/B → A 创建工作区并邀请 B → B 接受 → A 创建项目、B 创建任务（负责人 B）→ A 移除 B → B 用旧 Access Token 连接 `/ws`、STOMP CONNECT、SUBSCRIBE `/user/queue/notifications` → A 移动该任务 → B 在 5 秒内收到通知帧。复现结束后 A 软删工作区清理。

### 9.2 测试统计

| 测试类别 | 应执行数量 | 通过数量 | 失败数量 | 未执行数量 | 结论 |
|---|---:|---:|---:|---:|---|
| 后端本地 JUnit（非容器） | 123 | 123 | 0 | 0 | 通过 |
| 后端 PostgreSQL Testcontainers | 12 | 0 | 0 | 12 | **未验证**；Docker 不可用导致自动跳过 |
| 后端 Redis Testcontainers | 2 | 0 | 0 | 2 | **未验证**；Docker 不可用导致自动跳过 |
| 后端 JUnit 合计 | 137 | 123 | 0 | 14 | `BUILD SUCCESS`，但集成层无本次运行证据 |
| 前端 TypeScript 类型检查 | 1 | 1 | 0 | 0 | 通过 |
| 前端 ESLint | 1 | 1 | 0 | 0 | 通过 |
| 前端生产构建 | 1 | 1 | 0 | 0 | 通过（有 >500 kB chunk 警告） |
| 前端 Vitest | 21 | 21 | 0 | 0 | 通过 |
| Playwright E2E | 2 | 2 | 0 | 0 | 通过（本机 dev 栈，真实后端） |
| 安全边界复现（P0-01） | 1 | 0 | 1 | 0 | **漏洞成立**：被移除成员收到工作区通知内容 |
| k6 性能场景 | 1 | — | — | 1 | 本次未重跑；历史 `result.json` 与报告存在不一致 |
| JaCoCo/覆盖率 | — | — | — | — | pom 未配置，无法统计 |

### 9.3 实际日志摘要

后端：

```text
[INFO] Running com.teamflow.integration.AuthWorkspaceIntegrationTest
[WARNING] Tests run: 12, Failures: 0, Errors: 0, Skipped: 12
...
[WARNING] Tests run: 2, Failures: 0, Errors: 0, Skipped: 2, Time elapsed: 0 s
[INFO] Tests run: 137, Failures: 0, Errors: 0, Skipped: 14
[INFO] BUILD SUCCESS
```

跳过原因（真实日志）：

```text
ERROR org.testcontainers.dockerclient.DockerClientProviderStrategy -- Could not find a valid Docker environment.
```

前端：

```text
> vue-tsc --noEmit          # exit 0
> eslint .                  # exit 0
 Test Files  7 passed (7)
      Tests  21 passed (21)
✓ built in 855ms
✓ 2 passed (16.3s)          # Playwright
```

构建有一条非阻断警告：`index-*.js 1,114.15 kB`，gzip 361.62 kB，超过 500 kB 提示阈值（P3-17）。

### 9.4 未执行测试及补齐方式

| 未执行项 | 原因 | 补齐方式 |
|---|---|---|
| PostgreSQL 12 个 Testcontainers 集成用例 | 本机 Windows 无 Docker，类上 `disabledWithoutDocker = true` | 在 CI 的 Ubuntu runner 或带 Docker 的环境执行 `./mvnw -B verify`；或启用 WSL Docker 并让 Maven 使用可用 Docker daemon |
| Redis 2 个 Testcontainers 用例 | 同上 | 同上；确认 Redis 缓存命中/失效/TTL 和权限即时失效实际路径 |
| Docker Compose / Nginx 部署 | 前五周核心不改生产环境，W6 范围；本机没有 Docker CLI | W6 启动真实 Compose，验证 `/ws` Upgrade、健康检查、JWT/Redis/数据库环境变量 |
| k6 5 分钟基线 | 未获准在大数据量本机数据集上重新压测，历史结果存在证据不一致 | 在隔离数据集按 `docs/PERF_BASELINE.md` 重跑，并保留完整 result.json 与阈值结论 |
| 覆盖率 | 项目未配置 JaCoCo/Vitest coverage | 增加报告生成但不改测试断言；以实际行/分支覆盖复核 70% 目标 |

本次没有“失败后跳过”的用例；14 个跳过均为容器不可用触发的自动跳过。任何集成测试“通过”的表述都必须以有 Docker 的 CI 或本地容器的真实执行为准。

---

## 10. 问题清单

> 统计：**P0 1 项，P1 6 项（其中 4 项核心、2 项 W6 部署集成），P2 19 项，P3 18 项**。同一根因的多个症状在功能矩阵和业务闭环中分别指出，但问题清单按根因归并。

### 10.1 P0（必须优先修复）

### P0-01 被移除成员仍可通过用户通知队列接收原工作区数据

- **问题编号**：P0-01
- **问题名称**：被移除成员仍可通过 STOMP `/user/queue/notifications` 接收原工作区任务/评论数据
- **严重等级**：P0
- **所属模块**：outbox / notification / realtime / task / comment
- **问题描述**：通知持久化路径在插入前复核成员，但 STOMP 推送路径继续使用事件快照中的 recipients，只排除 actor；被移除成员重连自己的用户队列后可继续收到任务标题、状态、评论摘要等数据。移除成员只关闭当时已建立的会话，不吊销其账号或 Refresh Token。
- **实际代码证据**：`OutboxPublisher.java:79-82`、`:108-123`（推送 recipients，无成员复核）；`NotificationService.java:55-60`（只有 DB 插入路径复核成员）；`StompAuthInterceptor.java:81-85`（`/user/**` 仅检查已认证）；`TaskService.java:215-226`；`CommentService.java:77-92`；`MemberService.java:95-96`。
- **复现步骤**：见第 9.1 节临时脚本步骤；本次实际返回 `MESSAGE destination:/user/queue/notifications`，payload 含 `"title":"Secret task title after removal"`，`receivedAfterRemoval=true`。
- **影响范围**：权限撤销后的数据泄露；范围限于被移除用户曾作为任务创建者/负责人等收件人快照的事件，但可持续到其他用户继续操作这些任务；且该用户可继续刷新 Access Token。
- **根本原因**：成员过滤只在持久化路径做，推送与持久化分叉；没有把“实际收件人集合”传给推送；用户队列订阅不校验工作区归属；权限撤销后没有事件/历史通知的访问策略。
- **建议修复方案**：让 `NotificationService.createFromEvent` 返回实际插入/允许的 recipients，或由推送前逐个复核成员；将推送移至数据库事务提交后；订阅 user queue 时不能替代工作区校验（事件收件人必须过滤）；成员移除/工作区删除时关闭相关会话；明确历史通知保留策略。
- **需要修改的文件**：`teamflow-server/src/main/java/com/teamflow/outbox/OutboxPublisher.java`；`NotificationService.java`；`StompAuthInterceptor.java`；`MemberService.java`；`RealtimeSessionRegistry.java`（按工作区关闭）；对应测试；按需 `NotificationMapper.xml`/`NotificationController`。
- **回归测试要求**：新增真实 PostgreSQL+STOMP 集成测试：移除 B 后重连并订阅 `/user/queue/notifications`，A 移动 B 原负责任务/发表评论，B 在超时内不得收到帧；移除前入队的延迟事件也不得推送；正常成员仍收到；若采用历史过滤，验证 `GET /api/notifications` 策略。

### 10.2 P1（本阶段必须修复）

### P1-01 前端认证状态与令牌刷新存在双轨/多通路，并发与失败均可能导致前后端状态不一致

- **问题编号**：P1-01
- **问题名称**：401 刷新/Pinia/STOMP 状态分裂，刷新失败后仍显示已登录、WebSocket 继续用旧 Token；刷新并发未全局单飞
- **严重等级**：P1
- **所属模块**：teamflow-web（api/http、stores/auth、App、realtime/stomp、router）
- **问题描述**：`http.ts` 的自动刷新只改模块级 `accessToken`，成功不更新 Pinia；失败只把模块变量置空，不调用 auth store `clear()`；`isAuthenticated` 仍为 true，路由守卫继续放行，WebSocket watcher 不触发。`authStore.bootstrap/refreshSession` 与拦截器 raw axios 是两套刷新，不共享 `refreshing`，并发时后端把令牌族整族撤销。拦截器还会对 `/auth/login` 的 401 触发刷新。
- **实际代码证据**：`teamflow-web/src/api/http.ts:24-29`、`:35-65`；`src/stores/auth.ts:7-14`、`:69-93`；`src/router/index.ts:60-71`；`src/App.vue:67-79`；`src/realtime/stomp.ts:95-137`；后端 `RefreshTokenService.java:36-55`。
- **复现步骤**：登录后使 Refresh 会话失效（另一处撤销/清除 Cookie/过期），任意 API 返回 401；界面仍显示已登录，路由不跳 login，WS 继续用旧 token。或在 Access Token 将过期时同时触发 REST 401 与 WS 1008 刷新，两个刷新请求竞争，后端撤销令牌族。
- **影响范围**：认证状态一致性、会话可用性、实时通道；用户在会话失效后卡死，登录失败时额外消耗刷新次数，多标签页/并发刷新会被强制登出。
- **根本原因**：Access Token 存在两份状态（模块变量与 Pinia）；刷新协调器分散在拦截器和 store；401 刷新未排除认证端点；前端只有单实例单飞，服务端没有并发刷新宽限。
- **建议修复方案**：把接入令牌与刷新操作统一到唯一 session/auth 服务，HTTP 层只调用它；成功后同步 Pinia 与 WS，失败后 clear 并通过路由跳 login；401 仅对非 auth 端点触发；刷新失败只通知一次；WS 从同一 auth store 读取 token；服务端串行化同令牌族刷新并明确并发失败方不会撤销胜出者新令牌（或设计明确的全失效语义 + 前端处理）。
- **需要修改的文件**：`teamflow-web/src/api/http.ts`；`stores/auth.ts`；`App.vue`；`router/index.ts`；`realtime/stomp.ts`；测试文件；后端 `RefreshTokenService.java`、`RefreshSessionMapper.xml`（若调整并发语义）。
- **回归测试要求**：Vitest mock：3 个并发 401 只发一次 refresh 且全部重放；刷新失败后 store 清空、路由跳 login；登录 401 不触发 refresh；刷新成功后 store/模块/WS token 一致；集成测试两个真实 HTTP 并发 refresh，结果符合明确语义且不产生可用已撤销令牌；E2E 用短 Access TTL 验证续期与 WS 重连。

### P1-02 工作区上下文与路由不同步，切换、新建、受邀与深链接场景错乱

- **问题编号**：P1-02
- **问题名称**：WorkspaceDetail 切换不重载；新建/接受邀请不刷新 workspaceStore；ProjectList 深链接不选中工作区
- **严重等级**：P1
- **所属模块**：teamflow-web（App、workspace store、WorkspaceDetailView、WorkspaceListView、AcceptInvitationView、ProjectListView）
- **问题描述**：① 顶栏切换工作区仅在参数上推送同一路由，WorkspaceDetail 只有 `onMounted(load)`，无 route 参数 watch；页面数据保留旧工作区，但按钮动作使用新 workspaceId。② 已有工作区的用户新建工作区或接受邀请后，store 列表不刷新；详情页仅在 list 长度为 0 时 load，`current` 为 null，项目/文档页的角色为 undefined，写按钮隐藏。③ 项目列表深链接不调用 ensureLoaded/select，使用持久化或空 current 推断角色。
- **实际代码证据**：`teamflow-web/src/App.vue:102-105`；`src/views/WorkspaceDetailView.vue:57-75`、`:177`；`src/views/WorkspaceListView.vue:33-39`；`src/views/AcceptInvitationView.vue:15-24`；`src/views/ProjectListView.vue:21-22`、`:36-54`；`src/stores/workspace.ts:22-23`、`:29-35`、`:43-49`。
- **复现步骤**：进入工作区 A 详情页，顶栏切到 B：URL 为 B，标题/成员仍 A；点击移除/改角色将用 B 的 workspaceId 操作 A 的 userId。或用户已有工作区 A，新建 B 后立即进入 B：项目列表显示“当前工作区 - / 角色 -”，OWNER 的新建按钮消失。直接打开 `/workspaces/{id}/projects` 也出现同样问题。
- **影响范围**：核心协作入口不可用或可误操作；跨工作区误操作在成员 ID 重叠时有真实写风险（后端仍校验目标成员，但会作用到新工作区同名用户）。
- **根本原因**：工作区上下文被复制到 Pinia、路由参数、组件本地状态三处，没有以路由/服务端权威值统一；缺少 route 参数监听和 store upsert/reload；部分页面用 `current.role` 推断权限。
- **建议修复方案**：以 `route.params.workspaceId` 为权威，建立 `useWorkspaceContext` 或 store `ensureLoaded(id)+select(id)+upsert`；路由参数变化时清理详情数据并 reload；创建/接受邀请后 `load()` 或 upsert 后 select；项目列表进入即 ensureLoaded；可在 RouterView 按 fullPath 强制重挂载。
- **需要修改的文件**：`teamflow-web/src/stores/workspace.ts`；`App.vue`；`views/WorkspaceDetailView.vue`；`WorkspaceListView.vue`；`AcceptInvitationView.vue`；`ProjectListView.vue`（也可在 `DocumentsView`/`ProjectDetailView` 统一）；测试。
- **回归测试要求**：E2E 增加 A 详情页顶栏切 B 后标题/成员/邀请更新且无旧数据；已有工作区用户新建第二工作区后立即显示新建项目/文档权限；已有用户接受邀请后下拉出现新工作区；ProjectList 深链接/刷新后角色和按钮正确。

### P1-03 项目删除/归档与任务写入无互斥，可留下可访问的活跃任务

- **问题编号**：P1-03
- **问题名称**：项目生命周期操作未锁项目行/未与看板写入串行化；并发下已删/已归档项目下出现活跃任务
- **严重等级**：P1
- **所属模块**：project / task / Mapper / PostgreSQL
- **问题描述**：任务创建先普通读项目并校验 ACTIVE，然后锁 TODO 列并插入；项目删除先 `softDeleteTasks` 再软删项目，不锁项目行。删项目的事务看不到其 UPDATE 开始后插入的新任务，FK 只检查父项目行存在（软删仍存在），因此可留下 `deleted_at IS NULL` 的任务。`TaskService.get/history` 只检查任务活跃、不检查项目，可按 taskId 读取该任务。归档（改为 ARCHIVED）与任务创建同理。
- **实际代码证据**：`TaskService.java:93-100`、`:285-288`、`:87-90`、`:163-167`；`ProjectService.java:91-98`、`:80-89`；`ProjectMapper.xml:60-68`；`V1__init.sql:118-121`；计划文档 `TeamFlow_42天逐日开发实施计划.md:124`。
- **复现步骤**：事务 A `DELETE /projects/{id}`，事务 B 在 A 提交前通过活跃校验并创建任务，B 的 INSERT 在 A 的 UPDATE 之后提交；随后 A 已软删项目，B 任务仍活跃，`GET /workspaces/{ws}/tasks/{taskId}` 返回 200。需要控制两事务交错，不是单线程顺序流程。
- **影响范围**：删除/归档语义失效，已删项目数据仍可被任务接口读取，Outbox 仍通知；项目级权限/审计事实不一致。
- **根本原因**：check-then-act；软删后 FK 无法阻止新子行；advisory lock 只覆盖看板列，不覆盖 project/workspace 生命周期；任务读取缺少父项目活跃校验。
- **建议修复方案**：项目删除/归档、工作区删除对项目行执行一致的行锁（`SELECT ... FOR UPDATE`），任务创建/修改/移动读取项目时用 `FOR SHARE` 或相同项目级 advisory lock，保持统一锁顺序；任务 get/history 做父项目可见性防御性校验；事务隔离策略记录为约束。
- **需要修改的文件**：`teamflow-server/src/main/java/com/teamflow/task/service/TaskService.java`；`project/service/ProjectService.java`；`project/mapper/ProjectMapper.java` + `.xml`；必要时 `WorkspaceService.java`；集成测试。
- **回归测试要求**：真实 PostgreSQL 并发测试：未提交的项目删除/归档与任务创建交错，断言最终无“已删项目下活跃任务”；归档项目下任务创建返回 409；任务详情/历史在项目已删时 404；不破坏现有顺序删除用例。

### P1-04 默认 JWT 密钥/默认 dev profile/部署模板缺少必填密钥

- **问题编号**：P1-04
- **问题名称**：仓库公开默认 HS256 密钥、默认 profile 为 dev，部署模板漏 `JWT_SECRET` 且无启动强校验
- **严重等级**：P1
- **所属模块**：config / deploy / docs / security
- **问题描述**：`application.yml` 把 `spring.profiles.default` 设为 dev，JWT secret 默认值为仓库公开字符串；`JwtProperties` 也带同一默认值；只有 prod profile 才强制 `${JWT_SECRET}`，但 `.env.example` 没有 `JWT_SECRET`。若按模板部署会启动失败，若漏设 profile 则会用公开密钥，可伪造任意 `sub` 的 Access Token。dev profile 还开启 MyBatis 参数日志。
- **实际代码证据**：`application.yml:8-9`、`:66-71`；`JwtProperties.java:12-15`；`application-prod.yml:12-15`；`JwtConfig.java:26-37`；`deploy/.env.example:1-19` 无 `JWT_SECRET`；`docs/DEPLOYMENT.md:95` 将 `JWT_SECRET` 标为必需；`application-dev.yml:10-23`。
- **复现步骤**：以 dev profile 启动（或直接 `java -jar` 不设 profile），用公开 secret 以 `iss=teamflow`、任意 `sub` 签发 HS256 JWT，访问 `/api/users/me` 或管理接口。生产按 `.env.example` 复制则因缺少 JWT_SECRET 启动失败。本次未进行伪造访问，结论来自配置静态证据和生产 profile 绑定语义。
- **影响范围**：认证完全绕过（在错误 profile 下）或生产不可启动（缺少环境变量）；SQL 参数日志还可能泄露业务数据。
- **根本原因**：不安全的默认值 + 依赖显式 profile/环境变量，却缺少启动拒绝开发默认值的 fail-closed 保护；部署模板与必需变量清单不一致。
- **建议修复方案**：JWT 密钥不设公开默认值（或仅 dev profile 显式提供并强制 `SPRING_PROFILES_ACTIVE`）；启动时拒绝生产环境使用 dev 默认密钥/开发数据库凭据；`.env.example` 增加 `JWT_SECRET` 占位与生成说明；生产关闭 MyBatis 参数日志。
- **需要修改的文件**：`teamflow-server/src/main/resources/application.yml`、`application-dev.yml`、`application-prod.yml`、`JwtProperties.java`；`deploy/.env.example`；部署文档；启动校验测试。
- **回归测试要求**：缺少密钥启动失败；prod 下使用默认密钥启动失败；伪造旧默认密钥的 token 被 401；prod 日志不输出 SQL 参数；按 `.env.example` 补齐密钥后 Compose 健康检查通过。

### P1-05（W6 集成）Nginx WebSocket 路由与真实 `/ws` 端点不匹配，生产来源未配置

- **问题编号**：P1-05
- **问题名称**：Nginx `location /ws/` 不匹配前端使用 `/ws`，且 `.env.example` 未设置 `APP_WEBSOCKET_ALLOWED_ORIGINS`
- **严重等级**：P1（W6 部署集成，不计入前五周核心功能完成度）
- **所属模块**：deploy/nginx、frontend realtime、backend config
- **问题描述**：前端 STOMP brokerURL 是 `${origin}/ws`；后端 endpoint 是 `/ws`；Nginx 配置只写 `location /ws/`，前缀不匹配无尾斜杠的 `/ws`，请求会落到 `/` 静态前端，WebSocket 握手失败（即使 Nginx 自动 301 到 `/ws/`，后端也没有 `/ws/` 端点）。此外 WebSocket allowed origins 默认仅 `http://localhost:5173`/`http://127.0.0.1:5173`，部署模板未提供生产 origin，生产握手会被拒。
- **实际代码证据**：`deploy/nginx/default.conf:28-35`；`teamflow-web/src/realtime/stomp.ts:112-117`；`teamflow-server/src/main/java/com/teamflow/config/WebSocketConfig.java:38-41`；`application.yml:77-79`；`deploy/.env.example` 无 `APP_WEBSOCKET_ALLOWED_ORIGINS`；`docs/DEPLOYMENT.md:227` 同样写 `/ws/`。
- **复现步骤**：按 Compose/Nginx 访问 `wss://<host>/ws`，Nginx location 命中 `/`，WebSocket 或 Upgrade 失败；即使路由修正，浏览器 Origin 为生产域名但 allowedOrigins 为 localhost，握手被 Origin 校验拒绝。本次未启动 Compose，属配置级静态复现。
- **影响范围**：生产环境任务/评论/通知实时协作全部不可用；用户看到反复重连。
- **根本原因**：开发代理使用 `/ws`，文档/Nginx 使用 `/ws/`，两处路径未统一；生产来源变量缺失。
- **建议修复方案**：Nginx 增加精确匹配 `location = /ws`（或统一改成 `location /ws`）并配置 Upgrade/Connection；在部署环境设置 `APP_WEBSOCKET_ALLOWED_ORIGINS` 为实际前端 origin；Upgrade smoke 测试覆盖握手与一条事件。
- **需要修改的文件**：`deploy/nginx/default.conf`；`deploy/.env.example`；`docs/DEPLOYMENT.md`；如需要，调整 `WebSocketConfig` 默认策略/允许来源列表。
- **回归测试要求**：真实 Nginx+Docker 环境下 STOMP CONNECT/SUBSCRIBE/SEND 与事件接收通过；错误 Origin 被拒；CI 可加 Nginx 配置 lint 与握手 smoke。

### P1-06（W6 集成）反向代理头未被解析，认证限流成为全站共享桶且会话 IP 失真

- **问题编号**：P1-06
- **问题名称**：ClientInfo 只使用 request.getRemoteAddr；Nginx 被当作所有用户的客户端 IP
- **严重等级**：P1（W6 部署集成；其限流本身是前五周功能）
- **所属模块**：auth/support、security config、deploy/nginx
- **问题描述**：Nginx 已注入 `X-Real-IP`/`X-Forwarded-For`，但应用没有配置可信转发头策略（未见 `server.forward-headers-strategy` 或 RemoteIpValve），`ClientInfo.ip()` 只读 `getRemoteAddr()`；经 Nginx 后全部请求的 IP 都是代理地址。登录 10 次/分钟、注册 5 次/分钟、刷新 30 次/分钟成为全站共享配额；Refresh/登录会话的 IP 都记成代理。一个未认证攻击者每分钟 10 次登录即可让所有用户 429。
- **实际代码证据**：`teamflow-server/src/main/java/com/teamflow/auth/support/ClientInfo.java:19-26`；`auth/controller/AuthController.java:130-136`；`deploy/nginx/default.conf:15-18`；`application.yml` 无 forward headers；`AuthService.java:73-77` 会话 IP 写入。
- **复现步骤**：Compose/Nginx 模式下从两个真实客户端 IP 登录；两者共享 `rate:auth:login:ip:<proxy>`；第 11 次任意来源登录 429。应用健康检查仍 UP，CI/E2E 直连后端不会暴露。未启动 Nginx，属配置级复现。
- **影响范围**：认证可用性（DoS）、暴力破解限流失去意义、会话审计 IP 错误。
- **根本原因**：假定 `remoteAddr` 是真实客户端，却部署在反向代理后；未定义可信代理链；限流只按 IP。
- **建议修复方案**：仅对可信代理启用转发头处理（Spring `server.forward-headers-strategy` 需配合受信网络边界；不要信任任意外部 XFF）；限流改为 IP+账号（规范化 email）双桶；会话 IP 复用可信解析结果；为代理配置与伪造头写测试。
- **需要修改的文件**：`teamflow-server/src/main/resources/application.yml`、部署配置；`ClientInfo.java`；`AuthController.java`；`RateLimitService`/调用点；Nginx 配置（限定 internal 网络）；测试。
- **回归测试要求**：模拟 Nginx 头、不同真实 IP 不共享桶；未可信来源伪造 XFF 不影响 key；第 11 次登录 429、另一 IP 正常；会话 IP 正确。

### 10.3 P2（后续计划修复）

### P2-01 过期邀请不释放 pending 唯一约束，无法自动重新邀请

- **问题编号**：P2-01
- **问题名称**：过期邀请仍被 `countPending` 和 `uk_invitation_pending` 视为待处理，重邀返回 409
- **严重等级**：P2
- **所属模块**：invitation / Mapper / PostgreSQL
- **问题描述**：创建邀请前检查 `accepted_at IS NULL AND revoked_at IS NULL`，不看过期时间；部分唯一索引也只看这两个字段；待处理列表同样不按 `expires_at` 过滤。邀请 7 天过期后仍占待处理位置，管理员必须先手动撤销才能再次邀请，自然过期流程不完整。
- **实际代码证据**：`InvitationService.java:68-71`、`:123-125`；`InvitationMapper.xml:32-37`、`:56-60`；`V1__init.sql:61-64`；`TECHNICAL_DESIGN.md:373`。
- **复现步骤**：为邮箱 X 创建工作区邀请，等待/将 `expires_at` 过到期后，作为 ADMIN 再次 `POST /workspaces/{ws}/invitations` 同一邮箱 → 服务层 `countPending>0` 返回 409；即使绕过检查，唯一索引仍冲突。邀请接受接口会正确拒绝过期，但无法自动重邀。
- **影响范围**：邀请生命周期；过期后正常再邀请被阻断，只能人工撤销。
- **根本原因**：pending 是派生状态而非显式状态；唯一索引谓词无法使用 `now()`；创建路径未把过期行转为 revoked。
- **建议修复方案**：创建事务内先把同 workspace+email 的已过期、未接受、未撤销邀请标记 `revoked_at=now()` 再插入；`countPending`/列表加 `expires_at > now()`；`markAccepted` 加 `expires_at > now()` 条件。长期方案可增加显式 `status`/清理任务。
- **需要修改的文件**：`invitation/service/InvitationService.java`；`InvitationMapper.java` + `.xml`；按方案可能需要新增 Flyway 迁移和清理任务；测试。
- **回归测试要求**：过期后重邀 200/201 且新邀请可用；旧邀请仍不能接受；待处理列表不把过期行当 pending；并发重邀仍只有一个 pending。

### P2-02 Outbox 提交前推送、租约无 fencing、DEAD 无运维出口

- **问题编号**：P2-02
- **问题名称**：Outbox 至少一次语义未实现完整（STOMP 先于事务提交；租约无 owner；DEAD 不可排查/重投）
- **严重等级**：P2
- **所属模块**：outbox / notification / realtime / PostgreSQL
- **问题描述**：投递事务内先 `dispatch`（含通知写入和 STOMP 推送）再 `markPublished`；若事务提交/状态更新失败，通知行回滚但消息已发出，事件重新领取后会再次推送。领取仅推进 `next_attempt_at` 30s 租约，状态更新只按 id，不校验租约/状态，超时 Worker 或旧 Worker 可覆盖 PUBLISHED/重复处理。DEAD 只有枚举/检查约束，无查询、错误原因、重投或告警出口。
- **实际代码证据**：`OutboxPublisher.java:50-69`、`:72-99`、`:102-107`；`OutboxMapper.xml:29-52`；`OutboxMapper.java:12-26`；`TECHNICAL_DESIGN.md:510`；`ADR.md:91`。
- **复现步骤**：让 `markPublished` 或提交失败（锁超时/连接中断/测试注入），观察 STOMP 已发送但通知查询无记录，事件再次领取后再次发送；或让一个 Worker 处理超过 30s，另一个 Worker 重领后，旧 Worker 成功回写 PUBLISHED；`markRetry` 可能把 PUBLISHED 改回 PENDING/DEAD。静态可证；需集成测试注入。
- **影响范围**：重复提示/重复拉取；通知持久化与实时时序不一致；多 Worker 状态失真；失败事件静默永久挂 DEAD。
- **根本原因**：外部副作用被放进 DB 事务；租约只靠时间；状态更新无 CAS；缺少运维界面/字段。
- **建议修复方案**：事务内只落通知和状态推进；事务提交后再推送（afterCommit 或单独发件箱），推送失败不回滚 DB；增加 `lease_token/claimed_by` 与带状态/租约条件的 CAS 更新；增加 `last_error` 与 DEAD 查询/重投入口；监控告警。
- **需要修改的文件**：`OutboxPublisher.java`；`OutboxMapper.java` + `.xml`；`OutboxEventEntity.java`；可能需要 Flyway 迁移；管理入口（可选）；测试。
- **回归测试要求**：注入 `markPublished` 失败后无提前推送、提交成功后仅一次；重复 eventId 不重复持久化；两 Worker 租约过期/旧 Worker 回写不污染 PUBLISHED；5 次失败进入 DEAD 且可查询/重投成功。

### P2-03 同列排序/拖拽仍产生 TASK_STATUS_CHANGED 通知

- **问题编号**：P2-03
- **问题名称**：同状态列重排被记录为状态变更事件，收件人收到虚假“状态变更为当前状态”通知
- **严重等级**：P2
- **所属模块**：task / outbox / notification
- **问题描述**：`move` 只在 `statusChanged` 时写历史/审计，但 Outbox 无条件追加 `TASK_STATUS_CHANGED`，配“状态变更为 targetStatus”的消息；发布器把该类型映射为通知类型并创建/推送。用户每次同列拖动都收到未读通知。
- **实际代码证据**：`TaskService.java:177-180`、`:196-226`；`OutboxPublisher.java:126-132`、`:79-83`；`TaskServiceTest.java:142-158`（只断言审计，未断言事件类型）。
- **复现步骤**：A 将任务从 TODO 列内一个位置拖到 TODO 另一位置（targetStatus 等于当前状态）；负责人/创建者（非 A）未读数 +1，通知内容为“状态变更为 TODO”。
- **影响范围**：通知噪声、误判状态、未读数失真。
- **根本原因**：Outbox 事件类型没有与 `statusChanged` 分支对齐；AUDIT 已改为 TASK_REORDERED 但事件未改。
- **建议修复方案**：仅状态变化时追加 `TASK_STATUS_CHANGED` 并生成通知；同列排序使用不产生个人通知的事件类型（如 `TASK_REORDERED`），发布器对 REORDERED 只推 topic 或忽略；更新测试。
- **需要修改的文件**：`TaskService.java`；`OutboxPublisher.java`；`TaskServiceTest.java`；相应集成测试。
- **回归测试要求**：同列 move 不产生通知、未读数不变，topic 行为符合约定；跨状态 move 仍产生正确通知；审计与事件语义一致。

### P2-04 看板 reindex 修改其他任务 position 但不递增 version

- **问题编号**：P2-04
- **问题名称**：列内重排对未移动任务隐式改 position、version 不变，其他客户端旧版本不会 409
- **严重等级**：P2
- **所属模块**：task / Mapper
- **问题描述**：当相邻 position 差值不足，`computePosition` 调用 `reindex`，`updatePosition` 只改 position/updated_at，不改 version，无版本条件；持有旧 version 的客户端对重排过的其他任务仍可提交移动，落点基于过期布局，可能产生与用户意图不一致的排序，且不回 409。
- **实际代码证据**：`TaskMapper.xml:92-95` 对比 `:74-79`；`TaskService.java:234-272`；`TaskServiceTest.java:142-174` 未覆盖 reindex 分支。
- **复现步骤**：构造列内 position 差值 ≤1（头部多次插入/相邻 1 和 2）触发 reindex；随后用重排前读取的 version 对另一任务执行 move → SQL 仍成功，顺序/版本语义不一致。
- **影响范围**：多用户看板顺序一致性、乐观锁语义、客户端冲突识别。
- **根本原因**：以任务为版本单元，但重排对其他任务是隐式写；缺少列级 revision。
- **建议修复方案**：reindex 的 `updatePosition` 同时 `version=version+1`；或引入 board/column revision 并在 move 请求校验；持锁批量更新并保证返回冲突语义。
- **需要修改的文件**：`TaskMapper.xml`；`TaskService.java`；测试。
- **回归测试要求**：强制触发 reindex，断言所有被重排任务 version 递增；用旧 version 移动被重排任务返回 409；列顺序稳定。

### P2-05 成员移除后存量负责人不清理，任务编辑持续 400

- **问题编号**：P2-05
- **问题名称**：移除成员只软删成员和关闭会话，不清任务负责人；全量 PUT 会要求旧负责人仍是活跃成员
- **严重等级**：P2
- **所属模块**：member / task
- **问题描述**：任务创建/更新都校验请求中的 assigneeId 是活跃成员；编辑为全量 PUT，前端会回传当前 assigneeId。成员被移除后，旧任务仍保留其 ID；其他成员只修改标题/优先级时因旧 assignee 不活跃收到 400。前端 `listMembers` 只返回活跃成员，任务负责人显示为 `#id`。重新邀请虽可复用成员行，但在此之前任务半不可编辑。
- **实际代码证据**：`MemberService.java:77-97`（无任务清理）；`TaskService.java:124-134`、`:296-300`；`UpdateTaskRequest.java:12-18`；`WorkspaceMemberMapper.xml:30-34`；`WorkspaceMemberMapper.xml:59-65`；`ProjectDetailView.vue:94-99`。
- **复现步骤**：B 负责任务 T → 管理员移除 B → A 打开 T，修改标题并保持 assignee 为 B 提交 PUT → `requireAssignee` 因 `findActive` 为空返回 400。只有同时清空/改派负责人才能保存。
- **影响范围**：正常成员管理流程造成存量任务不可编辑；负责人展示不完整；容易触发误清空。
- **根本原因**：成员移除与任务负责人生命周期没有联动；任务更新校验未区分“未变更的负责人”。
- **建议修复方案**：二选一并写入设计：① 移除成员时在同事务清空其活跃任务负责人（递增版本、审计/Outbox）；② 允许保留历史负责人，仅在 assignee 发生变化时校验活跃性，并在 DTO 返回 active/displayName 让前端表达“已移除”。保留软删成员行以维持 FK，不在本次破坏历史。
- **需要修改的文件**：`MemberService.java`；`TaskService.java`；`TaskMapper.xml`；`TaskDto.java`；前端看板/成员选择；测试；若清空则可能需要数据修复迁移。
- **回归测试要求**：移除成员后存量任务行为符合选定策略；新分配给软删成员仍拒绝；重新邀请后展示/负责人规则正确；离任成员的历史可见性符合产品策略。

### P2-06 权限缓存失效失败/回填竞态导致权限撤销延迟

- **问题编号**：P2-06
- **问题名称**：角色缓存读取命中即授权；失效失败被吞、DB 读后回填可覆盖 afterCommit 删除
- **严重等级**：P2
- **所属模块**：workspace/cache、security
- **问题描述**：缓存命中直接信任角色；失效是“删除前后两次”，删除异常仅日志；并发请求在移除事务前读到旧成员并在 afterCommit 删除后回填，旧角色可留 TTL 60s；Redis delete 失败时旧缓存可保留更久。被移除/降级成员在窗口内仍可写/访问审计。集成测试把 Redis 指向不可达端口，未覆盖真实缓存路径。
- **实际代码证据**：`WorkspaceAccess.java:46-59`；`MemberRoleCache.java:35-75`；`application.yml:80-82`；`MemberService.java:66-67`、`:91-92`；`InvitationService.java:145`；`WorkspaceService.java:109-110`；`AuthWorkspaceIntegrationTest.java:75-77`。
- **复现步骤**：请求 R 缓存 miss 后读 DB（旧角色）→ 移除/降级事务提交并删除缓存 → R 再 put 旧角色；随后 API 命中旧角色放行。或 Redis 删除失败后恢复。需真实 Redis 并发/故障测试；静态路径明确。
- **影响范围**：权限撤销非即时生效；被移除/降级成员可能继续写或读取敏感资源；Redis 故障恢复后旧权限残留。
- **根本原因**：cache-aside 的 DB 读后回填与失效无原子性；失效错误不可观测；缓存被当作权限事实源。
- **建议修复方案**：安全敏感操作或所有写操作强制 DB 校验；缓存值绑定成员版本/角色版本并使用 CAS/Lua；失效失败设置本地熔断，下次直接查 DB；TTL 只作兜底；监控失效失败。
- **需要修改的文件**：`WorkspaceAccess.java`；`MemberRoleCache.java`；调用点；测试。
- **回归测试要求**：启用真实 Redis 的并发“移除/降级与回填”测试，断言提交后无旧权限；Redis 删除异常/不可用后降级为 DB 的事实校验；审计等敏感接口不再仅依赖缓存。

### P2-07 Refresh Token 并发与令牌族撤销竞态

- **问题编号**：P2-07
- **问题名称**：同一 Refresh Token 并发刷新时失败方撤销整族，胜出方拿到的新 Token 也被撤销
- **严重等级**：P2
- **所属模块**：auth / refresh session
- **问题描述**：A 成功 `consume` 并插入新 Token；B 被阻塞后 `consume=0`，调用独立事务 `revokeFamily`，把 A 刚返回的新 Token 一起撤销。A 返回 200 但之后无法刷新。另有 `consume` 未带 `expires_at > now()` 的边界；真实并发未测试。
- **实际代码证据**：`RefreshTokenService.java:36-55`；`RefreshSessionMapper.xml:40-51`；`SessionRevocationService.java:23-26`；`RefreshTokenServiceTest.java:80-91`（mock）。
- **复现步骤**：同一 Refresh Cookie 并发发送两次 `POST /auth/refresh`（带同一 CSRF）；一个 200、一个 401；随后用 200 返回的新 Cookie 再刷新 → 401（族被撤销）。多标签页正常并发即可触发。
- **影响范围**：会话可用性/多设备体验；错误重放检测；安全与可用性边界。
- **根本原因**：把并发消费失败一律等同重放并整族撤销；没有会话/令牌族级互斥与对胜出者后继的保护；过期检查不在消费 SQL。
- **建议修复方案**：按 token family 加行锁/advisory lock，串行化校验-消费-签发；为并发请求提供短宽限/明显结果；确保撤销不会误杀已签发后继，或明确全失效语义并处理客户端；`consume` 加过期条件；真实并发测试。
- **需要修改的文件**：`RefreshTokenService.java`；`RefreshSessionMapper.xml`；`SessionRevocationService.java`；AuthController；测试。
- **回归测试要求**：真实 HTTP 并发刷新；一个成功一个新令牌可继续使用（按选定语义）；重放旧令牌仍撤销整族；过期边界；两个设备会话互不影响。

### P2-08 访问权撤销后的服务端残留（Access Token/WS/历史通知）

- **问题编号**：P2-08
- **问题名称**：Access Token 不可撤销、登出/工作区删除/撤销会话不终结实时会话，历史通知仍按用户身份可读
- **严重等级**：P2
- **所属模块**：auth / user / workspace / notification / realtime
- **问题描述**：JWT 无 jti/session/tokenVersion，解码只验签/issuer/过期；登出只撤销 Refresh；会话撤销只更新 refresh_sessions；不校验 `users.status`。工作区删除只软删成员，不调用 `closeUserSessions`，已有订阅可能继续收到删除前入队事件。通知列表/未读数只按 user_id，不关联成员活跃或工作区状态，移除/删除后历史任务标题、评论摘要仍可读。
- **实际代码证据**：`AccessTokenService.java:26-38`；`JwtConfig.java:30-37`；`AuthService.java:84-86`；`UserService.java:49-54`；`WorkspaceService.java:80-89`；`MemberService.java:95-96`；`NotificationMapper.xml:24-38`；`StompAuthInterceptor.java:57-73`。
- **复现步骤**：① 登出后继续用旧 Access Token 调 `/api/users/me`，应仍 200（需实际验证；TTL 15 分钟内）；② 把 `users.status` 设为 DISABLED 后旧 Token 仍可用；③ OWNER 删除工作区，已订阅成员不等重连仍可收到未投递事件（依赖竞态）；④ 被移除后 `GET /api/notifications` 仍返回原工作区历史 payload。
- **影响范围**：会话撤销/禁用用户的即时失效、删除工作区后的实时隔离、历史数据可见性策略。实际严重度低于 P0，因为需要已认证/已连接或历史数据。
- **根本原因**：资源服务器无 token 版本/会话绑定；登出只撤销刷新；工作区/通知查询没有把“当前成员身份/工作区活跃”作为读取条件；历史通知保留策略未定义。
- **建议修复方案**：引入 token version/session id 并在 JWT 校验/资源服务器轻量校验；登出、撤销会话、禁用用户后旧 token 401；登出联动关闭 WS；工作区删除发布不可见状态并关闭成员会话；通知查询按当前活跃工作区+成员过滤或明确历史保留策略并隔离。
- **需要修改的文件**：`AccessTokenService.java`、`JwtConfig.java`/安全链；`AuthService`、`UserService`、`WorkspaceService`；通知 Mapper/Service；`RealtimeSessionRegistry`；测试。
- **回归测试要求**：登出/撤销会话/禁用后旧 Access Token 401；工作区删除后既有订阅不再收事件；历史通知访问策略测试；Access TTL 内强制下线验证。

### P2-09 邀请 Token 位于 URL 路径并进入访问日志

- **问题编号**：P2-09
- **问题名称**：一次性邀请 Token 通过 URL 路径/前端路由传递，Nginx 访问日志可完整记录
- **严重等级**：P2
- **所属模块**：invitation / deploy/nginx / frontend router
- **问题描述**：接受接口为 `POST /api/invitations/{token}/accept`，前端路由为 `/invitations/:token/accept`；Nginx 的 `/api/` 和 `/` 访问日志未脱敏。能读日志/浏览器历史/Referer 的人可获取有效邀请 Token；若邀请邮箱尚未注册，结合无邮箱验证可被抢注接受（若 token 未过期）。
- **实际代码证据**：`InvitationAcceptController.java:28-30`；`docs/API.md:212`（禁止写入日志）；`teamflow-web/src/router/index.ts:51-55`；`deploy/nginx/default.conf:23-26`；`AuthService.java:38-55`（注册无需邮箱验证）。
- **复现步骤**：打开邀请链接，服务器访问日志出现完整 `/api/invitations/<raw>/accept` 或前端 `/invitations/<raw>/accept`；读取日志即可重放至今未接受的邀请。
- **影响范围**：邀请安全边界；已注册邮箱仍需匹配，但未注册邮箱可被抢注接受；Token 属于高熵秘密。
- **根本原因**：Token 放在可被基础设施日志记录的 URL path；访问日志未脱敏；缺少邮箱验证与 Referrer-Policy。
- **建议修复方案**：接受邀请改为 POST body/一次性码；如必须保留链接，使用 URL fragment（不发送到服务器）再由前端 POST，或最少对访问日志做路径 token 脱敏；设置 Referrer-Policy；明确未注册邮箱的接受/验证流程。
- **需要修改的文件**：`InvitationAcceptController.java`；前端路由/API；Nginx access log 配置/脱敏；可能 `InvitationService`；测试。
- **回归测试要求**：日志扫描不出现完整 token；未登录/未匹配邮箱接受失败；Token 一次性/过期；修改协议后 API/E2E 回归。

### P2-10 审计写入覆盖面不足，删除工作区后审计 API 不可查询

- **问题编号**：P2-10
- **问题名称**：工作区创建/更新/删除、邀请创建未审计；工作区软删后审计“保留但不可查”
- **严重等级**：P2
- **所属模块**：audit / workspace / invitation
- **问题描述**：设计要求的审计范围包括成员/邀请/项目/任务/文档/权限敏感操作；实现覆盖了大多数，但工作区生命周期无审计，邀请创建无审计；任务更新只记录 title/assigneeId，无旧值/priority/description/dueDate。V1 表注释声明工作区软删后审计保留可查，但 `AuditService.list` 先 `requireAtLeast` → `requireWorkspace` 只允许活跃工作区，删除后 HTTP 404，也没有其他查询入口。
- **实际代码证据**：`WorkspaceService.java:44-89`；`InvitationService.java:57-91`；`AuditService.java:52-59`；`WorkspaceAccess.java:40-48`；`WorkspaceMapper.xml:32-36`；`V1__init.sql:197-209`；`AuditLogController.java:31-38`；`TaskService.java:138-140`。
- **复现步骤**：OWNER 修改工作区名称/删除工作区 → 数据库 audit_logs 无对应行；删除后 GET `/api/workspaces/{id}/audit-logs` 404，原审计只能直接查库。修改任务 priority/dueDate → 审计无对应旧/新值。
- **影响范围**：追溯能力、合规、事故分析；权限敏感操作缺少证据。
- **根本原因**：工作区/邀请创建遗漏 `auditService.record` 调用；查询模型与活跃工作区强绑定；审计 payload 未构造 old/new。
- **建议修复方案**：在相应事务内补审计；记录关键变更的 old/new；设计已删工作区审计查询路径（仅原 OWNER/ADMIN 或平台运维，经独立授权，不应简单绕过鉴权）；补查询测试。
- **需要修改的文件**：`WorkspaceService.java`；`InvitationService.java`；`TaskService.java`；`AuditService.java`/Mapper/Controller；可能新增端点与权限；测试。
- **回归测试要求**：工作区创建/更新/删除有审计；邀请创建有审计；审计失败时业务回滚；删除后授权用户可查、非授权 403/404；任务更新审计含关键 old/new。

### P2-11 OWNER 转让/成员变更缺少并发控制与影响行数校验

- **问题编号**：P2-11
- **问题名称**：OWNER 转让与 ADMIN 移除成员/改角色并发可破坏“唯一 OWNER + owner_id 一致”
- **严重等级**：P2
- **所属模块**：workspace / member / Mapper / PostgreSQL
- **问题描述**：转让先 `updateOwner`，再无条件下调原 OWNER、升目标；并未检查目标更新行数。成员移除/改角色先读角色，再按 `workspace_id,user_id` 更新，不带期望角色/活跃条件，也不检查行数。V2 只保证至多一个活动 OWNER，不保证至少一个/与 owner_id 同人。并发转让与 ADMIN 移除目标可以形成 owner_id 指向已移除用户、无活动 OWNER 的状态。
- **实际代码证据**：`WorkspaceService.java:95-114`；`MemberService.java:47-75`、`:77-97`；`WorkspaceMemberMapper.xml:44-52`；`V2__workspace_single_owner.sql:12-14`。
- **复现步骤**：OWNER A 向成员 B 转让；ADMIN C 并发移除 B（或 B 改角色/自移除）。需要两个数据库会话；最终可能 A=ADMIN、B 被软删且 owner_id=B 或无人为 OWNER；随后无法通过 API 转让/删除。
- **影响范围**：工作区所有权、成员管理、后续操作全部不可恢复（需人工 DB 修复）。
- **根本原因**：无行锁/条件更新/影响行数检查；父子不变量跨表只能应用层保证。
- **建议修复方案**：转让/移除/改角色统一锁顺序（workspace 行、成员行）；使用带期望角色和 `deleted_at IS NULL` 的条件 update 并检查 1 行，0 行回滚 409；捕获唯一/约束异常映射 409；数据库可选触发器保护；补真实并发测试。
- **需要修改的文件**：`WorkspaceService.java`；`MemberService.java`；`WorkspaceMemberMapper.java` + `.xml`；必要时 V7 迁移/触发器；测试。
- **回归测试要求**：真实 PostgreSQL 并发转让+移除/改角色/自移除，断言唯一活动 OWNER 且 owner_id 一致；0 行不被当作成功；无 500；恢复/重新邀请路径符合规则。

### P2-12 降级为 VIEWER 的历史作者仍可删除文档/评论

- **问题编号**：P2-12
- **问题名称**：文档/评论删除的“作者”分支未叠加 MEMBER 最低写权限
- **严重等级**：P2
- **所属模块**：document / comment / RBAC
- **问题描述**：`DocumentService.delete` 先要求成员，再允许“作者本人或 MANAGER+”；`CommentService.delete` 先要求成员，再允许“作者或 ADMIN+”。角色矩阵规定 VIEWER 文档/评论只读。用户从 MEMBER 降为 VIEWER 后仍可删除自己的历史内容，直接调用能成功；前端文档页隐藏按钮，但评论文档“作者”按钮/直调 API 可见，前端不是安全边界。
- **实际代码证据**：`DocumentService.java:101-110`；`CommentService.java:98-111`；`TECHNICAL_DESIGN.md:421-429`、`:387-390`（作者删除规则与只读矩阵存在冲突）；`DocumentsView.vue:23`、`:261-266`。
- **复现步骤**：MEMBER 创建文档/评论 → OWNER 将其角色改为 VIEWER → 该用户携带自己的 JWT 调 DELETE → 返回 204，资源被软删。
- **影响范围**：RBAC 只读约束被破坏；权限降级不具有即时约束力；设计规范本身有歧义。
- **根本原因**：作者规则与角色规则叠加顺序不明确；删除接口没有统一 PermissionManager 的最低写权限检查。
- **建议修复方案**：产品明确“作者是否可删”的规则；若矩阵优先，删除前强制 `requireAtLeast(MEMBER)` 再判断作者/管理角色；若作者优先，修订矩阵并说明 VIEWER 例外。统一文档/评论删除权限表达式和测试。
- **需要修改的文件**：`DocumentService.java`；`CommentService.java`；前端按钮权限；`TECHNICAL_DESIGN.md`/API 文档；测试。
- **回归测试要求**：降级 VIEWER 后删除 403；MEMBER 作者、MANAGER/ADMIN 规则；非作者 MEMBER 删除他人仍 403；前端入口与后端规则一致。

### P2-13 前端未交付后端已实现的会话、审计、工作区编辑、个人资料页面

- **问题编号**：P2-13
- **问题名称**：会话管理、审计查询、工作区编辑、个人资料无 UI/路由/API 封装
- **严重等级**：P2
- **所属模块**：teamflow-web
- **问题描述**：后端有 `GET/DELETE /users/sessions`、`PATCH /users/me`、`PUT /workspaces/{id}`、`GET /audit-logs`；前端无对应 API 模块/页面/路由（仅 `updateWorkspace` 封装存在但无调用）。E2E 的审计仅通过 API 验证，不代表用户可在产品中访问。
- **实际代码证据**：`UserController.java:44-72`；`AuditLogController.java:17-38`；`workspaces.ts:56-60`；`router/index.ts:8-56`；`App.vue:123-143`；`core-flow.spec.ts:156-165`。
- **复现步骤**：登录后全站导航无会话、审计、个人资料入口；工作区详情无编辑按钮；直接访问不存在路由会被重定向首页。
- **影响范围**：产品功能完整性；多设备安全管理、审计可见性、工作区维护无法通过 UI 完成。
- **根本原因**：后端功能先于前端页面交付，第五周联调只覆盖主流程，未把 API 全部变成页面入口。
- **建议修复方案**：补 `api/users.ts`/`api/audit.ts`；新增会话列表/撤销、个人资料、审计列表（OWNER/ADMIN 入口、分页、动作筛选）、工作区详情编辑；在顶栏用户菜单和详情页放入口；按角色隐藏并保留后端校验。
- **需要修改的文件**：前端 router、api、stores、views/App、组件；E2E/组件测试；API 文档入口说明。
- **回归测试要求**：OWNER 能看到审计/会话入口，MEMBER 不可见且直访失败；撤销会话后对应 Refresh 不能再刷新；工作区改名立即反映在列表/顶栏；个人资料修改持久化。

### P2-14 中文搜索短词/索引性能证据不足，文档仍保留已删除 FTS 描述

- **问题编号**：P2-14
- **问题名称**：1–2 字中文查询无法利用 pg_trgm，现有 EXPLAIN 只有顺序扫描；文档与实现不一致
- **严重等级**：P2
- **所属模块**：search / document / docs
- **问题描述**：SQL 为 `title ILIKE '%q%' OR content_md ILIKE '%q%'`，按 `similarity(title,q)` 排序；GIN trigram 对 1–2 个汉字不能提取足够 trigram，可能退化为扫描。实际 POC 小数据和 10k 最坏查询均为 Seq Scan，暂无选择性查询使用 GIN 的证据。TECHNICAL_DESIGN 第 10 节仍写 GIN 支持“选定的全文检索表达式”，但 FTS 已被 V6 删除，查询也没有 tsquery。
- **实际代码证据**：`SearchService.java:30-42`；`DocumentMapper.xml:59-74`；`V4__document_search_indexes.sql:2-8`；`V6__drop_unused_search_index.sql:1-2`；`docs/SEARCH_POC.md:33-52`；`docs/PERF_BASELINE.md:54-67`；`docs/TECHNICAL_DESIGN.md:555-561`。
- **复现步骤**：在大量中文文档中查询 1–2 字词（例如“发布”“灰度”）；用 `EXPLAIN (ANALYZE, BUFFERS)` 验证无法走 trigram；对比 3 字以上选择性查询。当前本地集成/搜索用例均未执行。
- **影响范围**：中文搜索短词性能、P95 目标、容量估计；文档/验收口径不一致。
- **根本原因**：trigram 方案天然不适合 1–2 字；GIN 索引没有租户局部化和 deleted 过滤；验收证据不足以证明优化。
- **建议修复方案**：补 2/3 字中文、英文、数字、特殊字符的真实 PG 回归；用选择性语料验证 GIN 计划；根据产品决定最小查询长度、pg_bigm/zhparser/外部搜索或接受限制；修正文档；可将 GIN 索引改为 partial（`WHERE deleted_at IS NULL`）并评估 `workspace_id` 查询过滤的代价。
- **需要修改的文件**：`SearchService.java`；`DocumentMapper.xml`；可能的 V7 索引；`docs/TECHNICAL_DESIGN.md`/`SEARCH_POC.md`/`PERF_BASELINE.md`；测试。
- **回归测试要求**：有 Docker CI 的中文/特殊字符/空查询/索引测试；EXPLAIN 断言至少 3 字选择性查询可用 GIN；短词策略有明确测试与文档。

### P2-15 文档列表/搜索读取完整正文仅为生成 160 字摘要

- **问题编号**：P2-15
- **问题名称**：DocumentMapper 列表/搜索都查 `content_md` 全文，响应只返回 160 字摘要
- **严重等级**：P2
- **所属模块**：document / search / Mapper
- **问题描述**：`findPage` 和 `search` 都选择完整 `content_md`；`DocumentSummaryDto.from` 在 Java 内存中正则计算摘要。列表最多 100 条，每条正文最大 100k 字符，单次可能搬运大量数据；`DocumentService` 和 `SearchService` 都如此。摘要优化只改了 DTO，没有改 SQL 投影。
- **实际代码证据**：`DocumentMapper.xml:26-33`、`:59-67`；`DocumentSummaryDto.java:12-29`；`DocumentService.java:48-55`；`SearchService.java:36-42`；`PageQuery.java:12-25`。
- **复现步骤**：准备大正文文档（接近 100k 字符）数万篇；打开 `GET /documents?size=100` 或搜索高命中词，观察 DB 读取/响应时间；SQL 仍读取全文。
- **影响范围**：数据库 I/O、JDBC 内存、GC、列表/搜索响应时间；k6 未覆盖长正文。
- **根本原因**：摘要仅作为 DTO 转换实现，未调整投影；摘要生成在应用层。
- **建议修复方案**：列表不查询正文；搜索可通过 `left(content_md, N)` 或 SQL 摘要/摘要列只取必要部分（WHERE 仍完整匹配）；必要时持久化摘要。避免应用层对整篇正文做多次正则。
- **需要修改的文件**：`DocumentMapper.xml`；`DocumentService.java`；`SearchService.java`；可能新增迁移/摘要列；测试。
- **回归测试要求**：Mapper/集成测试断言列表/搜索响应不包含全文、SQL 不取全文或仅取前缀；大正文压测；摘要内容正确。

### P2-16 限流 TTL 非原子、Redis 故障 fail-open 且无熔断

- **问题编号**：P2-16
- **问题名称**：`INCR` 与 `EXPIRE` 分两步，TTL 丢失可永久 429；Redis 故障时同步等待并放行全部敏感接口
- **严重等级**：P2
- **所属模块**：common/ratelimit / Redis
- **问题描述**：`tryConsume` 在 count==1 时单独 `expire`；如果第二步失败/进程崩溃，key 没有 TTL，计数持续增长，用户永久 429（TTL<0 时只返回窗口秒数但不会补 TTL）。Redis 异常被抓后直接放行，且每次请求都 warn；Redis 超时 2s，在故障时每个认证/搜索请求都可能增加延迟。没有熔断/本地失败缓存。
- **实际代码证据**：`RateLimitService.java:30-45`；`application.yml:26-32`；`AuthController.java:130-136`；`DocumentController.java:92-96`；Redis 故障集成测试 `AuthWorkspaceIntegrationTest.java:75-77`（本地跳过）。
- **复现步骤**：Mock 让 `increment` 成功而 `expire` 失败（或进程在两者之间退出），随后 count 持续超过阈值且 `Ttl<0`，用户一直 429；Redis 停机时认证/搜索限流失效；高并发下每请求等待连接超时。需故障注入/真实 Redis 测试。
- **影响范围**：认证可用性、搜索可用性、暴力破解防护、日志量。
- **根本原因**：固定窗口由非原子命令组合；没有 TTL 修复；Redis 降级策略过于宽松且无熔断。
- **建议修复方案**：Lua 原子完成 INCR/首次 EXPIRE/TTL 修复，返回计数+TTL；Redis 故障使用本地令牌桶/失败关闭策略（按风险），加熔断和日志节流；可考虑滑动窗口。认证限流结合账号维度。
- **需要修改的文件**：`RateLimitService.java`；调用点；可能本地限流实现/配置；测试。
- **回归测试要求**：并发/故障注入验证 TTL 存在、过期恢复；Redis 不可用时按明确策略处理；429 Retry-After；日志节流；与 P1-06 组合测试代理 IP。

### P2-17 前端未统一映射 403/404/409/429 及业务错误码

- **问题编号**：P2-17
- **问题名称**：HTTP 层只处理 401；页面丢弃服务端 code/message/traceId/Retry-After
- **严重等级**：P2
- **所属模块**：teamflow-web（http、views、stores）
- **问题描述**：`http.ts` 的响应错误只对 401 刷新；没有全局错误归一化。登录失败固定提示“邮箱或密码”，搜索 429 也提示“搜索失败”，角色不足/不存在/版本冲突/业务冲突多数只提示通用失败或直接跳转。`ApiResponse` 的 code/message/traceId、429 的 Retry-After 未使用。
- **实际代码证据**：`http.ts:52-66`；`stores/auth.ts:34-36`；`SearchView.vue:30-35`；`ProjectListView.vue:99-100`；`ProjectDetailView.vue:164-167`；`ApiResponse.java:12-20`；`ErrorCode.java:8-18`。
- **复现步骤**：连续输错密码 11 次/分 → 429 却提示检查邮箱密码；MEMBER 删除他人文档得到 403 却提示通用失败；不存在的任务/项目多被统一重定向或“保存失败”；409 文案混合状态机/版本冲突。
- **影响范围**：可诊断性、用户操作、限流/权限体验。
- **根本原因**：错误处理分散到页面，未建统一 API 错误模型；只关注 401 刷新。
- **建议修复方案**：拦截器统一提取 status/code/message/traceId/headers；提供 `normalizeApiError`；各页按 code 映射文案；只对适用端点刷新 401；展示 `traceId` 便于支持；429 读取 Retry-After。
- **需要修改的文件**：`teamflow-web/src/api/http.ts`、新增 error/helpers；各 views/stores；测试。
- **回归测试要求**：Vitest 覆盖 400/401/403/404/409/429/500/网络错误；409 不同 code 不同文案；429 显示重试秒数；保留已登录/刷新语义。

### P2-18 文档保存 409 直接丢弃本地草稿

- **问题编号**：P2-18
- **问题名称**：文档版本冲突处理后加载最新版并覆盖用户未保存编辑，无草稿/合并/对比
- **严重等级**：P2
- **所属模块**：teamflow-web（DocumentsView）
- **问题描述**：保存收到 409 后 GET 最新文档并直接覆盖 form/saved、mode=view，用户刚编辑的内容无提示地丢失。协作场景常见。
- **实际代码证据**：`DocumentsView.vue:136-148`；version 更新接口在 `documents.ts`；后端 version 更新 `DocumentMapper.xml:46-52`。
- **复现步骤**：A/B 打开同一文档 v1；A 保存 v2；B 编辑并保存 → 409 → B 的草稿被最新版替换，只看到“已加载最新版本，请重新编辑”。
- **影响范围**：数据丢失风险、协作体验。
- **根本原因**：冲突 UI 只考虑刷新，不保留本地输入。
- **建议修复方案**：保存前保留草稿副本/结构；409 时显示冲突面板，提供查看最新、保留我的副本、复制/比较；不要自动覆盖未保存内容；实时事件提示“文档已更新”。
- **需要修改的文件**：`DocumentsView.vue`；可能新增冲突 Dialog/组件；测试。
- **回归测试要求**：组件测试 mock 409 断言草稿仍在且给出选项；E2E 双上下文冲突验证；用户选择后合并/覆盖语义明确。

### P2-19 自动化测试关键路径缺失、集成用例本地跳过、无覆盖率证据

- **问题编号**：P2-19
- **问题名称**：前端无 http/router/STOMP/组件测试；后端 Controller 覆盖薄；Docker 门控使本地绿灯不验证数据库；无覆盖率
- **严重等级**：P2
- **所属模块**：测试 / CI / 工程质量
- **问题描述**：前端只有 7 个 API/Store spec、21 个用例，API spec 全部 mock 掉 `./http`；没有 http 拦截器、路由守卫、STOMP、组件、拖拽、XSS 测试。后端 29 个测试类中 Controller 级仅 2 个；12 个 PG + 2 个 Redis 用例在无 Docker 环境跳过；无 JaCoCo/Vitest coverage，项目计划 70% 无数据。
- **实际代码证据**：`teamflow-web/src/**/*.spec.ts`（7 个）；`package.json` 已有 `@vue/test-utils`/jsdom 但未使用；`teamflow-server/src/test` 29 个文件；`AuthWorkspaceIntegrationTest.java:62-64`；`RedisMemberRoleCacheTest.java:20-22`；`pom.xml` 无 JaCoCo；本次 `Tests run 137...Skipped 14`。
- **复现步骤**：本次运行 `npm run test:unit`（21 通过）与 `mvnw test`（14 skipped）；无法用现有测试捕获 P0-01、P1-01～P1-03、P2-04、P2-11。
- **影响范围**：回归保护、CI 绿灯可信度、交付验证。
- **根本原因**：测试偏向幂等成功路径/Mock 单元；容器用例默认跳过；前端测试只覆盖封装层；质量门禁无覆盖率。
- **建议修复方案**：在 CI 提供 Docker 并让集成测试失败即失败（不要无 Docker 绿灯）；补 Controller MockMvc、真实并发/事务、CSRF 负例、缓存真实 Redis、刷新并发、WS 移除、前端 http/router/STOMP/组件/E2E 多场景；配置覆盖率报告并设门槛。
- **需要修改的文件**：`src/test/**`（后端）；`teamflow-web/src/**/*.spec.ts`、E2E；`ci.yml`；`pom.xml`/`vite.config.ts`（覆盖率工具）；不需改业务逻辑。
- **回归测试要求**：CI 无跳过地执行 12 PG + 2 Redis；P0-01 及每个 P1 有回归用例；e2e 拆分并清理；覆盖率有报告且达到约定阈值。

### 10.4 P3（有序优化）

### P3-01 通知类型存在无生产者的枚举；评论删除后历史通知仍保留原文摘要

- **问题编号**：P3-01
- **问题名称**：`INVITATION_ACCEPTED`/`MEMBER_ROLE_CHANGED` 从未产生；评论软删后通知 payload 仍保留摘录
- **严重等级**：P3
- **所属模块**：notification / outbox / comment / domain
- **问题描述**：通知枚举和数据库 CHECK 允许 5 类，但 `OutboxPublisher.notificationTypeOf` 只映射 COMMENT/TASK；成员改角色和邀请接受只写审计，不写 Outbox，因此这两类通知永远不会出现。另，评论创建时把前 80 字 `excerpt` 写入 Outbox/通知 payload；评论软删只更新评论行并发 COMMENT_DELETED 事件，不清理历史通知，接收者仍可从通知 API 读取原评论摘要，与评论 DTO 的删除脱敏语义不一致。
- **实际代码证据**：`NotificationType.java:4-9`；`V1__init.sql:190-192`；`OutboxPublisher.java:126-132`；`MemberService.java:66-69`；`InvitationService.java:140-148`；`CommentService.java:85-92`、`:98-111`；`NotificationService.java:47-60`；`NotificationDto.java:16-25`。
- **复现步骤**：改成员角色/接受邀请后查通知，无对应通知；创建评论并生成接收者通知，删除评论后接收者 `GET /api/notifications`，payload 仍有原 excerpt。
- **影响范围**：通知功能完整性、删除语义一致性、潜在内容留存。
- **根本原因**：枚举/文档先于业务事件生产者；Outbox payload 存了内容副本且未做删除联动。
- **建议修复方案**：明确 MVP 是否真的需要这两类通知：需要则补 Outbox 生产与发布映射；不需要则裁剪枚举/CHECK/文档。评论删除时清理/脱敏关联通知，或通知只存 taskId/commentId 不存评论摘要。
- **需要修改的文件**：`OutboxPublisher.java`、`MemberService.java`、`InvitationService.java`、`CommentService.java`/NotificationService、`NotificationType.java`；可能迁移 V1 CHECK（新增版本）；测试。
- **回归测试要求**：角色变更/邀请接受按产品约定产生/不产生通知；重复事件不重复通知；删除评论后通知不暴露原文；枚举契约测试覆盖数据库。

### P3-02 审计脱敏宣称白名单实为关键词黑名单

- **问题编号**：P3-02
- **问题名称**：`AuditService` 仅过滤 7 个敏感关键字，只递归 Map/List，遗漏新敏感 key 与其它结构
- **严重等级**：P3
- **所属模块**：audit
- **问题描述**：类注释说“changes 只允许白名单字段”，实际是 `FORBIDDEN_KEYS` 子串匹配；`apiKey`、`credential`、`jwt`、`sessionId` 等不会过滤；只处理 Map/List，不处理 Set/数组/POJO；不扫描值。当前调用点没有泄露敏感值，但未来扩展容易误写审计表。
- **实际代码证据**：`AuditService.java:19-27`、`:61-95`；`AuditServiceTest.java:45-68`。
- **复现步骤**：调用 `record(..., Map.of("apiKey","secret"))` 会写入审计 JSON，可用单测验证。
- **影响范围**：审计表敏感信息泄露技术债、合规风险。
- **根本原因**：用黑名单代替 action 级字段白名单；值级识别缺失。
- **建议修复方案**：按 action 定义允许字段；递归覆盖任意集合/数组/POJO；对值前缀/模式做脱敏；限制字段长度；更新注释与测试。
- **需要修改的文件**：`AuditService.java`；调用点（传白名单结构）；测试/文档。
- **回归测试要求**：敏感 key 变体/数组/嵌套测试；正常字段保留；审计查询显示脱敏结果。

### P3-03 任务自定义排序缺稳定次级键，优先级按字符串排序

- **问题编号**：P3-03
- **问题名称**：`PageQuery.sort` 仅任务默认追加 id；priority/status 按 VARCHAR 字母序
- **严重等级**：P3
- **所属模块**：task / common paging / Mapper
- **问题描述**：项目列表自定义排序时固定追加 id，但任务列表 `SortWhitelist.resolve(..., "position ASC, id ASC")` 不传 stableColumn；`sort=priority` 的 SQL 没有稳定次序，LIMIT/OFFSET 可能翻页重复/漏项；HIGH/LOW/MEDIUM/URGENT 按字典序不是业务顺序。默认 position 排序正常。
- **实际代码证据**：`TaskService.java:44-50`、`:72-84`；`SortWhitelist.java:22-28`；`TaskMapper.xml:48-56`；`ProjectService.java:49`。
- **复现步骤**：多个同优先级任务用 `sort=priority` 分页，顺序不稳定，优先级序为 HIGH→LOW→MEDIUM→URGENT。
- **影响范围**：列表分页一致性、排序 UX。
- **根本原因**：字段白名单未区分业务枚举顺序；稳定性未统一。
- **建议修复方案**：自定义排序追加 id；priority/status 使用 CASE/映射枚举 sort rank（或数据库枚举列）；补排序契约。
- **需要修改的文件**：`TaskService.java`；`SortWhitelist.java` 或 Mapper；测试。
- **回归测试要求**：并列值翻页无重复/遗漏；priority/status 按业务顺序；默认排序不变。

### P3-04 重复删除忽略影响行数，删除任务后待投递通知仍会产生

- **问题编号**：P3-04
- **问题名称**：并发删除会重复审计/Outbox；任务删除不取消/过滤待投递通知
- **严重等级**：P3
- **所属模块**：task / project / comment / document / outbox / notification
- **问题描述**：删除任务/项目/评论/文档在查询后无条件写审计/Outbox，忽略 `softDelete` 返回 0 行；两个并发删除都返回成功并重复写审计，违背设计“重复删除返回 404”。任务删除后，之前入队的 COMMENT/TASK 事件仍会被 Outbox 投递并生成通知，通知只校验接收成员，不校验任务是否活跃；用户会收到指向已删任务的通知。
- **实际代码证据**：`TaskService.java:151-161`；`ProjectService.java:91-98`；`CommentService.java:108-110`；`DocumentService.java:110-114`；`OutboxPublisher.java:72-99`；`NotificationService.java:55-60`；`TECHNICAL_DESIGN.md:398-399`。
- **复现步骤**：并发对同一资源 DELETE，两个 204 且重复审计（需真实并发）；创建任务/评论后立即删除任务，等待 Outbox，接收者收到通知但通知中的 taskId 404。
- **影响范围**：审计真实性、重复事件、用户误导。
- **根本原因**：忽略更新行数；投递时没有资源可见性校验；删除与 Outbox 生命周期未清理。
- **建议修复方案**：删除以受条件 UPDATE 的影响行数判定成功，0 行按 404/409；并发串行化；投递时对任务/资源活跃性做校验或删除时取消关联 PENDING 事件；通知历史保留策略明确。
- **需要修改的文件**：四个 Service 的删除逻辑；`OutboxPublisher.java`/NotificationService；测试；不一定要迁移。
- **回归测试要求**：并发双删只一个成功且审计一条；删除后待投递事件不生成新通知或明确标记；普通删除历史仍按设计保留。

### P3-05 归档项目仍允许任务-文档关联/解除和评论删除

- **问题编号**：P3-05
- **问题名称**：ADR-015 归档只读在 link/unlink 和评论删除上不完整
- **严重等级**：P3
- **所属模块**：document / comment / project
- **问题描述**：归档项目后，`DocumentService.link/unlink` 只校验任务/文档活跃，不查项目状态；`CommentService.delete` 也不检查项目状态。项目只读语义出现例外，与前端仍显示评论输入框/按钮的情况相互印证。
- **实际代码证据**：`DocumentService.java:131-149`；`CommentService.java:98-111`；`ADR.md:76-81`；`TaskService.java:93-96`、`:124-128`；`ProjectDetailView.vue:543-547`。
- **复现步骤**：ARCHIVED 项目下调用 link/unlink 或删除评论，服务端成功；新建评论/任务被拒绝。
- **影响范围**：归档只读语义、数据一致性、审计可信度。
- **根本原因**：项目状态校验分散，各写操作未统一检查。
- **建议修复方案**：明确归档规则（推荐所有项目内容写操作拒绝，评论删除作为权限例外需文档记录），统一项目状态检查/权限层；前端按项目状态禁用。
- **需要修改的文件**：`DocumentService.java`；`CommentService.java`；`ProjectDetailView.vue`；测试/ADR。
- **回归测试要求**：归档后 link/unlink/评论删除按约定 403/409；恢复后可用；现有 task/comment 正常。

### P3-06 任务文档关联的索引、清理策略、实时事件不足

- **问题编号**：P3-06
- **问题名称**：`task_documents` 反向查询无索引、软删关联无清理、link/unlink 无 Outbox
- **严重等级**：P3
- **所属模块**：document / task / Mapper / realtime
- **问题描述**：复合主键 `(task_id, document_id)` 不支持 `findTaskIdsByDocument` 只按 document_id 的查询；任务/文档软删后关联保留且 API 隐藏，但没有清理/监控；link/unlink 只写审计、无 Outbox，其他用户的评论抽屉关联列表不会实时刷新。
- **实际代码证据**：`V1__init.sql:167-177`；`DocumentMapper.xml:87-103`；`TaskService.java:151-161`；`DocumentService.java:131-149`；`ProjectDetailView.vue:377-381`。
- **复现步骤**：数据库大量关联后按 documentId 反查，查看 EXPLAIN；客户端 A link 文档，客户端 B 打开任务抽屉，不手动刷新看不到；软删文档后关联行仍在。
- **影响范围**：性能、数据膨胀、协作体验。
- **根本原因**：关联表只按正向访问设计，缺少清理/事件配套。
- **建议修复方案**：增加 `(workspace_id, document_id)` 索引；明确清理策略（物理清理或接受并监控）；link/unlink 发 Outbox 或客户端刷新策略；审计仅在真正插入/删除时写。
- **需要修改的文件**：`task_documents` 索引迁移（V7）；`DocumentMapper.xml`；`DocumentService.link/unlink`；测试/前端。
- **回归测试要求**：反向查询使用索引；软删后列表隐藏；重复 link/unlink 幂等；实时更新可见或不承诺实时并在文档说明。

### P3-07 通知索引与查询不匹配；前端固定 30 条且打开抽屉不随推送刷新

- **问题编号**：P3-07
- **问题名称**：通知查询按 user_id 但索引以 workspace_id 开头；前端无分页、通知列表实时不更新
- **严重等级**：P3
- **所属模块**：notification / Mapper / frontend
- **问题描述**：`idx_notification_unread` 是 `(workspace_id,user_id,created_at) WHERE read_at IS NULL`，但 `findPage/count/countUnread/markAllRead` 都只按 user_id；列表按 created_at DESC, id DESC。前端只取 30 条，无分页；实时事件仅刷新未读数，抽屉已打开时新通知不出现；markRead/markAll 无失败处理。
- **实际代码证据**：`V1__init.sql:194-195`；`NotificationMapper.xml:24-52`；`teamflow-web/src/stores/notifications.ts:25-45`；`App.vue:86-88`、`:107-110`。
- **复现步骤**：制造 >30 条通知，第 31 条无法在 UI 看到；打开通知抽屉再产生通知，列表不更新；大数据 EXPLAIN 显示索引不匹配。
- **影响范围**：通知可访问性、查询性能、实时体验。
- **根本原因**：索引按早期 workspace 维度设计，查询后改为全局用户；前端未实现分页/实时列表刷新。
- **建议修复方案**：增加 `(user_id,created_at DESC,id DESC)` 与用户级 unread 索引；前端分页/加载更多；抽屉打开时收到事件也 load；错误提示。
- **需要修改的文件**：V7 索引迁移；Mapper（如需）；notifications store/App；测试。
- **回归测试要求**：>30 条分页可达；新通知在抽屉打开时出现；未读计数一致；EXPLAIN 命中用户索引。

### P3-08 项目 owner 固定创建者、可为 NULL 且无外键/变更入口

- **问题编号**：P3-08
- **问题名称**：项目负责人语义不完整，数据库不能保证 owner 合法
- **严重等级**：P3
- **所属模块**：project / DB
- **问题描述**：`CreateProjectRequest` 无 ownerId，`ProjectService` 固定 ownerId=当前用户；`UpdateProjectRequest` 无 owner 字段，没有变更 API/UI。V1 的 `projects.owner_id` 可 NULL 且没有用户 FK（created_by 有）。若产品要求“项目负责人”可独立指派，该功能未实现；若不要求，文档应明确 owner=creator。
- **实际代码证据**：`ProjectService.java:64-77`；`UpdateProjectRequest.java:9-12`；`V1__init.sql:83-96`；`docs/API.md:244`。
- **复现步骤**：创建项目时不能传 owner；创建后无字段可改；直接 DB 写入不存在用户亦可（无 FK）。
- **影响范围**：项目负责人功能完整性/数据完整性。
- **根本原因**：领域语义未定；服务端生成正确但缺变更能力；缺 FK。
- **建议修复方案**：产品确认 owner 是否等于创建者；不可变则文档固化并考虑 NOT NULL/FK；可变则补 manager+ 接口、UI、审计与成员校验。
- **需要修改的文件**：`ProjectService.java`、DTO、Mapper、前端、迁移、文档；测试。
- **回归测试要求**：按选定语义验证 owner 字段；非法用户/非成员被拒；owner 变更权限与审计。

### P3-09 项目缓存未实现

- **问题编号**：P3-09
- **问题名称**：设计列出的 `cache:project:{workspaceId}:{projectId}` 无实现
- **严重等级**：P3
- **所属模块**：cache / project
- **问题描述**：Redis 只用于成员角色缓存与限流；无项目缓存类、Key 或读写路径。项目查询每次都走 DB。该设计在 TECHNICAL 11 节列为建议 Key；对 MVP 不是阻断，但不能把它算作已完成功能。
- **实际代码证据**：全库无项目缓存实现；`docs/TECHNICAL_DESIGN.md:569-577`；`MemberRoleCache.java` 仅成员；`ProjectService.java` 每次 mapper 查询。
- **复现步骤**：读取项目详情/列表并抓 Redis key，无项目 key；修改项目后无缓存失效逻辑。
- **影响范围**：性能优化项未落地，不是正确性缺陷。
- **根本原因**：项目缓存未纳入当前迭代；未定义失效/一致性策略。
- **建议修复方案**：根据性能画像决定是否实现；若实现，Key 必须含 workspace+project、TTL/jitter、更新/删除失效与 afterCommit，避免和权限缓存混淆；先在架构文档明确。
- **需要修改的文件**：如需实现，新增缓存组件/服务调用、配置、测试；无需因本项改动现有代码。
- **回归测试要求**：缓存命中/失效/租户隔离/事务后失效/Redis 降级；若不做，文档改为“未实现/非 MVP”。

### P3-10 文档与实现多处不一致

- **问题编号**：P3-10
- **问题名称**：测试数量、时间线、搜索 FTS、缓存 Key、转让契约、任务历史可追溯等文档漂移
- **严重等级**：P3
- **所属模块**：docs
- **问题描述**：`TESTING.md` 5.0 只列 2 条集成用例，实际 12；`DEVELOPMENT_PROGRESS.md` 的测试数量（65/68/89）与本次 137 不符；当前日期 2026-12-14，但文档把 2027-01 的第三至五周标记为已完成，时间线自相矛盾；TECHNICAL 10 节仍称 GIN 支持全文检索而 V6 已删除 FTS；缓存 Key 文档为 `rbac:ws:...` 实际为 `tf:member-role:...`；转让文档称原 OWNER 可指定角色，实际固定 ADMIN、非成员返回 404 而文档写 409；TESTING 说软删后任务历史可查询，接口实际 404。
- **实际代码证据**：`docs/TESTING.md:98-118`、`:131-134`；`docs/DEVELOPMENT_PROGRESS.md:26`、`:47`、`:109`、`:115`；`docs/TECHNICAL_DESIGN.md:539-561`、`:443`、`:572`、`:621-633`；对应实现见 P2-14、P3-13、P2-10。
- **复现步骤**：对照文档与 `mvnw test`/接口/配置即可复现。
- **影响范围**：验收口径、维护者判断、审计证据可信度。
- **根本原因**：实现快速推进，进度文档与设计文档未同步更新；计划日期被提前/补记。
- **建议修复方案**：以当前代码和测试为准更新文档；写清已实现/未实现、测试数量、已知限制；删除过期“完成”标记；按实际审计日期修正时间线；文档变更与代码一起审查。
- **需要修改的文件**：`docs/TESTING.md`、`DEVELOPMENT_PROGRESS.md`、`TECHNICAL_DESIGN.md`、`API.md`、`README.md`、`DEPLOYMENT.md`。
- **回归测试要求**：文档对照清单；审查变更必须带文档同步。

### P3-11 Swagger/OpenAPI 公开，Actuator metrics 任意认证用户可访问

- **问题编号**：P3-11
- **问题名称**：生产暴露 Swagger，metrics 只要求认证无角色限制
- **严重等级**：P3
- **所属模块**：security / actuator / springdoc
- **问题描述**：`/v3/api-docs/**`、`/swagger-ui/**` permitAll；Actuator 暴露 health/info/metrics，`/actuator/metrics` 只要求已认证，无管理员角色限制。生产会扩大攻击面和指标信息暴露。
- **实际代码证据**：`SecurityConfig.java:56-62`；`application.yml:45-55`；`application-prod.yml:17-24`。
- **复现步骤**：匿名访问 `/v3/api-docs`、`/swagger-ui.html`；普通成员访问 `/actuator/metrics`。
- **影响范围**：信息暴露/攻击面，不是核心业务数据泄露。
- **根本原因**：配置统一、未分 profile 限制；Actuator 没有独立管理面/角色。
- **建议修复方案**：生产关闭 Swagger；Actuator 仅在管理端口/内网或特定角色可用；prod 只保留健康探针；补权限测试和部署文档。
- **需要修改的文件**：`SecurityConfig.java`；profile 配置；Nginx；测试/文档。
- **回归测试要求**：匿名/普通成员不可访问 metrics；生产 OpenAPI 关闭；健康检查仍可用。

### P3-12 BCrypt 超过 72 字节的多字节密码注册返回 500

- **问题编号**：P3-12
- **问题名称**：Bean Validation 按字符限制 64，但 BCrypt 按字节上限 72；多字节密码触发未处理异常
- **严重等级**：P3
- **所属模块**：auth / security / exception handling
- **问题描述**：`RegisterRequest.password` 只 `@Size(max=64)` 按字符；例如 40 个中文字符+字母+数字仅约 43 字符但 >72 字节。Spring Security 7.1.3 的 BCryptPasswordEncoder.encode 抛 `IllegalArgumentException: password cannot be more than 72 bytes`，被全局兜底为 500。登录 matches 超长返回 false（本机验证），所以问题在注册。
- **实际代码证据**：`RegisterRequest.java:9-15`；`SecurityConfig.java:23-26`；`GlobalExceptionHandler.java:76-81`；本次用 JShell 在 Spring Security 7.1.3 实测 `encode` 对 73 ASCII/超过 72 字节多字节输入抛异常。
- **复现步骤**：用 40 个中文 + `A1` 作为密码（字符 <64、字节 >72）调用 `POST /api/auth/register` → 500。
- **影响范围**：注册异常/可用性；用户收到无意义 500。
- **根本原因**：长度单位与 BCrypt 字节限制不一致；没有捕获编码异常。
- **建议修复方案**：按 UTF-8 字节限制密码（或明确拒绝超过 72 字节并返回 400）；在注册前校验；登录同样做输入边界；补异常映射。
- **需要修改的文件**：`RegisterRequest.java`；`AuthService`/AuthController；`GlobalExceptionHandler`；测试。
- **回归测试要求**：73 ASCII、多字节超限注册返回 400；64 字节内正常；登录超长不 500；消息不泄露内部异常。

### P3-13 所有权转让契约与设计不一致

- **问题编号**：P3-13
- **问题名称**：目标非成员返回 404 而设计 409；原 OWNER 固定降为 ADMIN，不能指定角色
- **严重等级**：P3
- **所属模块**：workspace / API / docs
- **问题描述**：设计 6.2.1 写“原 OWNER 改为 ADMIN 或请求指定的其他角色”，并要求移除/降级 OWNER 或转让非成员返回 409；实现固定 ADMIN、DTO 只有 userId、非成员抛 404。既有测试也锁定了 404。API 文档未说明可不指定角色。功能上转让事务可用，但契约需统一。
- **实际代码证据**：`WorkspaceService.java:102-113`；`TransferOwnershipRequest.java:6`；`WorkspaceServiceTest.java:100-113`；`TECHNICAL_DESIGN.md:439-442`。
- **复现步骤**：OWNER 向非成员 userId 转让 → 404；向成员 A 转让后原 OWNER 必为 ADMIN，不能按设计请求其他角色。
- **影响范围**：API 契约、客户端预期、审计验收。
- **根本原因**：设计保留了可配置角色，实现选择简化版本；文档未同步。
- **建议修复方案**：产品决定是否支持原 OWNER 目标角色；支持则扩展 DTO/校验；不支持则修订设计；错误码按 API/租户语义统一（404 合理，但应改文档）并补事务/并发测试。
- **需要修改的文件**：`TransferOwnershipRequest.java`；`WorkspaceService.java`；`docs/TECHNICAL_DESIGN.md`/API；测试。
- **回归测试要求**：非成员/自我转让错误码；原 OWNER 角色按约定；并发转让；审计。

### P3-14 前端体验/实时/权限态细节与可访问性不足

- **问题编号**：P3-14
- **问题名称**：搜索/关联结果不可打开、文档中心不消费实时事件、拖拽/归档/404/403/响应式等 UI 缺口
- **严重等级**：P3
- **所属模块**：teamflow-web
- **问题描述**：搜索/任务关联的文档标题不可点击；文档中心不订阅 `/topic/.../documents`；拖拽无 `dragend` 清理；归档项目未禁用按钮；无 404/403 页面；未知路由静默首页；`.page` 960px 与 5×200px 看板在桌面溢出；无键盘拖拽/ARIA/媒体查询；错误一律重定向。通知只取 30 条（另有 P3-07），登录/注册 401 会触发不必要刷新（P1-01）。
- **实际代码证据**：`SearchView.vue:67-71`；`ProjectDetailView.vue:501-505`、`:195-209`、`:406-410`；`DocumentsView.vue:1-17`；`router/index.ts:56`；`styles.css:64-67`；`ProjectDetailView.vue:572-577`；`App.vue:123-143`。
- **复现步骤**：搜索后无法进文档；他端新建文档当前页不更新；无 `dragend` 在拖出列后松手可能导致后续 drop 使用旧 dragging；归档项目按钮可点但请求 409；访问不存在路由回首页；375px 屏幕看板溢出。
- **影响范围**：用户体验/可访问性/可维护性；不影响后端数据正确性但影响交付质量。
- **根本原因**：功能优先于交互打磨；缺少统一 UI 状态组件/路由鉴权态；实时订阅未覆盖所有业务页面。
- **建议修复方案**：文档结果/关联可点击并支持 query 打开；文档中心订阅事件并提示冲突；加 dragend 与归档禁写；新增 404/403 页；响应式横向滚动/断点；组件化 PageHeader/ErrorState；键盘可达；通知分页。部分不要求 MVP，可排期。
- **需要修改的文件**：`SearchView.vue`、`DocumentsView.vue`、`ProjectDetailView.vue`、`router`、`App.vue`、可能新增组件/styles；测试。
- **回归测试要求**：点击结果进入文档；实时事件更新列表；拖拽取消无请求；归档按钮禁用；404/403 页面；375/768/1440 视野；键盘操作。

### P3-15 跨模块直接访问 Mapper/表，模块边界耦合

- **问题编号**：P3-15
- **问题名称**：多个 Service 直接注入其他模块 Mapper 进行读取，违背模块化单体的边界约束
- **严重等级**：P3
- **所属模块**：多个后端业务模块
- **问题描述**：Controller 没有直接调 Mapper，但 Service 之间通过 Mapper 跨模块读表；如 TaskService→ProjectMapper/WorkspaceMemberMapper，CommentService→ProjectMapper/TaskMapper，DocumentService→TaskMapper，InvitationService→UserMapper/WorkspaceMemberMapper，UserService→RefreshSessionMapper。可运行，但业务规则分散，模块演进和 ArchUnit 约束缺失。
- **实际代码证据**：`TaskService.java:52-58`；`CommentService.java:35-39`；`DocumentService.java:33-37`；`InvitationService.java:39-44`；`UserService.java:24-28`；`AuditService.java:29-31`。
- **复现步骤**：代码导入即可见；无架构测试防止新增直接依赖。
- **影响范围**：可维护性、模块边界、测试隔离。
- **根本原因**：模块共用数据表，缺少只读 Query Service/共享领域契约；未启用 ArchUnit。
- **建议修复方案**：为跨模块只读场景提供明确的接口/门面（如 ProjectQueryService/MembershipQueryService）或批准共享 Kernel；添加 ArchUnit 分层测试；不要求立即重构，但新增代码应遵守。
- **需要修改的文件**：相关 Service/Mapper 依赖；新增模块接口；测试/架构文档。
- **回归测试要求**：ArchUnit 断言 Controller→Service、Service→本模块 Mapper/允许接口；跨模块查询走约定门面。

### P3-16 XSS 防护仅前端 DOMPurify，缺少恶意 Markdown 回归与 CSP

- **问题编号**：P3-16
- **问题名称**：Markdown 在后端原样存储，唯一富文本渲染点虽已 DOMPurify，但无 XSS 自动化/策略头
- **严重等级**：P3
- **所属模块**：document / teamflow-web / deploy
- **问题描述**：`marked.parse` + `DOMPurify.sanitize` 是正确方向，本次未发现可利用点；但后端不过滤 HTML/Markdown，任何新增渲染点/其他客户端都依赖自身消毒；没有恶意 Markdown 测试、没有 CSP/Referrer-Policy（Referrer 还关联邀请 token）。
- **实际代码证据**：`DocumentsView.vue:40`、`:278-279`；`CreateDocumentRequest.java:7-10`；`DocumentService.java:67-68`；搜索/标题使用插值；Nginx 无 CSP/Referrer-Policy。
- **复现步骤**：写入包含 `<script>`、`<img onerror>`、`javascript:` 链接的 Markdown，页面预览被 DOMPurify 清洗；新增未消毒渲染点即可复现（当前无）。
- **影响范围**：XSS 防御纵深/未来回归风险；不等于当前已存在可利用 XSS。
- **根本原因**：安全边界只在单个前端渲染点；缺 CSP/测试/其他客户端约束。
- **建议修复方案**：保持“存储原始文档、渲染时消毒”策略并在文档说明所有渲染点必须消毒；加恶意 Markdown 组件/E2E 测试；Nginx 加 CSP、Referrer-Policy、X-Content-Type-Options；若需要服务端导出/渲染再评估后端消毒。
- **需要修改的文件**：前端测试/可能 render helper；Nginx 配置；文档。
- **回归测试要求**：恶意 Markdown 不执行脚本、链接协议受限；安全头存在；导出/新渲染点审查清单。

### P3-17 前端入口包约 1.11MB，未进一步拆分

- **问题编号**：P3-17
- **问题名称**：Vite 生产构建入口 chunk 1,114.15 kB（gzip 361.62 kB），仅提示未处理
- **严重等级**：P3
- **所属模块**：teamflow-web build
- **问题描述**：构建输出 `dist/assets/index-*.js 1,114.15 kB`，Vite 报告超 500 kB。业务路由已懒加载但 Element Plus/依赖可能集中；首屏加载和缓存效率不理想。当前功能不受阻断。
- **实际代码证据**：`teamflow-web` 本次 `npm run build` 输出；`package.json` 依赖；无手动 chunk 配置。
- **复现步骤**：运行 `npm run build` 查看 warning 和 dist 大小。
- **影响范围**：Web 首屏性能、移动网络体验。
- **根本原因**：依赖集中、未配置 manualChunks/组件按需；非本次核心正确性。
- **建议修复方案**：评估按需引入 Element Plus/组件拆分/manualChunks，设置合理 chunk 警告阈值但不要只隐藏警告；保留 lazy routes。
- **需要修改的文件**：`vite.config.ts`、组件 import；构建测试。
- **回归测试要求**：构建无未解释大包；关键路由控制 chunk；Lighthouse/首屏预算（若纳入验收）。

### P3-18 性能/E2E 证据的可重复性不足，既有 k6 文件内部不一致

- **问题编号**：P3-18
- **问题名称**：k6 result.json 的阈值标记与报告矛盾；E2E 单条长用例、清理与限流耦合
- **严重等级**：P3
- **所属模块**：perf / e2e / quality evidence
- **问题描述**：`perf/k6/result.json` 中 `http_req_failed` 的 `value=0`，但 `passes=0, fails=5867, thresholds.rate<0.01=false`，与 `PERF_BASELINE.md` “失败率 0%、阈值通过”和检查结果存在冲突，不能确认门禁实际通过；E2E 单条超长用例、末尾才清理、无 try/finally，每次注册 3 用户并多次登录，靠近真实限流阈值，重复运行可能触发 429；覆盖不含 401/重连/角色管理/文档冲突。
- **实际代码证据**：`perf/k6/result.json`（http_req_failed 对象）；`docs/PERF_BASELINE.md`；`teamflow-web/e2e/core-flow.spec.ts:38-175`、`:167-171`；`playwright.config.ts`。
- **复现步骤**：读取 `result.json` 对应节点即可见矛盾；连续运行 E2E 多次可能触发限流；用例中途失败会残留工作区/用户。
- **影响范围**：性能/E2E 作为质量证据的可信度；测试维护成本。
- **根本原因**：k6 结果导出/阈值口径未核对；E2E 未做清理隔离，依赖真实限流和固定数据。
- **建议修复方案**：在隔离环境重跑 k6，确认阈值并保留原始日志/版本/数据规模；拆分 E2E 用例，afterEach/finally 清理，测试配置提高限流或使用专用账号/IP；补关键异常场景；将性能测试与功能门禁分开标记。
- **需要修改的文件**：`perf/k6/*`、`perf` 报告、`e2e/*.spec.ts`、`playwright.config.ts`、测试数据脚本/CI；不涉及业务源码。
- **回归测试要求**：k6 结果可重复且阈值自洽；E2E 拆分为独立可重跑用例，无残留；限流不导致偶发失败；CI 稳定。

## 11. 修复优先级与实施计划

### 11.1 立即修复（进入第六周前）

0. **先修 P0-01**：通知推送按实际收件人复核，移除成员不能收到新帧；增加真实 PostgreSQL+STOMP 回归；同时消除对已撤销成员的推送。
1. **P1-01**：前端认证状态统一、单飞刷新、Pinia/STOMP 同步；补 401/并发/失败测试。
2. **P1-02**：工作区上下文改由路由+服务端驱动，补切换/新建/受邀/深链接 E2E。
3. **P1-03**：项目生命周期与任务写入共同锁，修任务父项目可见性，补并发测试。
4. **P1-04**：移除公开默认 JWT 密钥风险，部署模板补必填变量，启动 fail-closed。
5. 在具备 Docker 的环境执行 `./mvnw -B verify`，确认 PG 12 个、Redis 2 个集成用例不再跳过；运行前端 E2E 和构建。

### 11.2 任务计划

| 任务 | 覆盖问题 | 依赖 | 复杂度 | 预计修改模块 | 验收标准 | 是否需数据库迁移 |
|---|---|---|---|---|---|---|
| T0 | P0-01 | 无 | 中 | outbox、notification、realtime、member、测试 | 被移除成员重连/延迟事件均无 workspace payload；正常成员仍收到；集成测试通过 | 否（若要求清理历史通知才可能需要） |
| T1 | P1-01、P2-07 | T0 的 STOMP 测试设施可复用 | 高 | web `http.ts`/auth store/App/stomp/router；后端刷新并发 | 401 单飞、成功后状态同步、失败清空/跳 login、WS 用新 token；并发 refresh 行为符合明确语义 | 否 |
| T2 | P1-02、P3-14（相关部分） | 无 | 中 | web workspace store、App、工作区/项目/文档页面 | 切换/新建/接受邀请/深链接后角色与数据一致；E2E 可复现通过 | 否 |
| T3 | P1-03 | 无 | 高 | project/task Service、Mapper、集成测试 | 并发删/归档与任务创建交错后无活跃孤儿任务；详情/历史父项目 404 | 否（需锁/事务，不改表） |
| T4 | P1-04 | 无 | 低 | server application*.yml、JwtProperties、deploy/.env.example、文档 | 缺密钥/默认密钥在非 dev 启动失败；模板可启动；伪造 token 测试拒绝 | 否 |
| T5 | P1-05、P1-06 | T4 | 中 | nginx、deploy/env、ClientInfo、AuthController、application 配置 | Compose 下 `/ws` Upgrade 成功、正确 Origin 通过、错误 Origin 拒绝；认证限流按真实客户端/账号生效 | 否 |
| T6 | P2-01、P2-09 | 无 | 中 | invitation Service/Controller/Mapper、前端路由/Nginx 日志 | 过期可重邀；日志不泄露 token；旧 API 兼容/迁移方案明确 | 可选（显式状态字段时新增迁移） |
| T7 | P2-02、P3-18（相关） | T0（推送收件人测试） | 高 | outbox Mapper/Publisher、notification、可能出现配置/监控 | 提交后推送、并发/失败不重复、无状态回退、DEAD 可查/重投；回归通过 | 是（建议 `lease_token`/`last_error`） |
| T8 | P2-03、P2-04、P2-05、P2-11、P2-12 | 无 | 高 | task/member/workspace Mapper/Service、测试 | 同列排序无通知、reindex version 递增、负责人移除策略明确、OWNER 不变量不被破坏、VIEWER 按只读矩阵生效 | 可选（负责人清理/触发器时） |
| T9 | P2-06、P2-08、P3-11 | T7 部分可并行 | 高 | cache、auth/user/workspace、notification、realtime、security | 缓存失效不延迟授权；登出/撤销/删除工作区/禁用账号立即失效；敏感端点权限收口 | 可能需要（token version/session 绑定） |
| T10 | P2-10、P3-01、P3-02 | 无 | 中 | audit、workspace、invitation、task、comment、notification | 工作区生命周期/邀请创建有审计；删除后授权可查；审计脱敏白名单；死通知类型/摘要策略明确 | 否 |
| T11 | P2-13、P2-17、P2-18、P3-14 | T1/T2 | 高 | web api/router/views/components | 会话/审计/工作区编辑/个人资料入口可用；错误统一映射；文档冲突保草稿；关键 UX/404/403 修复 | 否 |
| T12 | P2-14、P2-15、P3-03、P3-06、P3-07 | 无 | 中 | search/document/notification Mapper、索引迁移、前端 | 中文/短词/特殊字符真实 PG 测试；GIN 使用证据；列表不取全文；索引命中；排序稳定；通知分页 | 是（索引迁移 V7） |
| T13 | P2-16、P3-11 | T5 | 中 | RateLimitService、Redis、Actuator/Swagger 配置 | TTL 原子、429 恢复；Redis 故障有明确策略；生产管理端点权限收口 | 否 |
| T14 | P2-19、P3-16、P3-18 | T0/T1/T3 | 高 | 后端测试、前端 spec/E2E、CI、覆盖率配置 | CI 真实跑完 PG 12 + Redis 2；P0/P1 回归、XSS、401/重连、并发、删除语义全覆盖；k6 可重复且阈值一致 | 否 |
| T15 | P2-06 之外 P3 项（P3-04/05/08/09/10/13/15/17、剩余 P3-14） | 视具体项 | 低-中 | 相应模块、文档、前端 | 按各 P3 验收标准；不影响本轮 P0/P1 关闭 | 视项而定（owner FK/缓存/索引另立迁移） |

### 11.3 实施顺序说明

- P0-01 与 T1/T2/T3 互不强依赖，但 T0 的 STOMP 测试设施可复用；建议同一迭代先关闭 P0，再关闭核心 P1，避免仅修复显性问题。
- T7 与 T0 必须联动：推送前复核成员只解决 P0，若不把推送移出数据库事务并处理租约 fencing，故障重试仍会重复提示。
- T5 依赖部署环境，可以在 T4 后并行；T13 的网关 IP 处理需依赖 T5 的可信代理配置，避免只改限流实现而仍拿到代理 IP。
- 数据库迁移应单独提交：T7 的 Outbox 字段、T12 的索引、T9 的 token version（如采用）都需要新增 Flyway V7+，并补空库/升级测试。
- T14 不应等到最后才做；它应和每个 P0/P1 修复一起新增回归用例，否则 CI 绿灯仍不可信。

---

## 12. 是否具备进入第六周的条件

### 12.1 判定

**修复指定问题后进入第六周。**

不是“可以进入”：前五周不能按“已完成”验收，尤其存在已实测的 P0 权限撤销泄露、前端认证状态不一致、工作区切换错乱、项目删除并发下可留活跃任务，以及默认 JWT 密钥风险。

也不是“暂不具备进入条件”：项目不是空壳，核心模块和测试资产已经具备，问题主要是局部权限/状态一致性修复、测试补齐和部署配置纠偏；没有需要重做架构或更换技术选型的证据。完成下列条件后可以进入第六周。

### 12.2 进入第六周前必须满足

1. **关闭 P0-01**：被移除成员重连后收不到任何原工作区数据的 STOMP 帧；真实 PostgreSQL+STOMP 集成测试通过。
2. **关闭 P1-01、P1-02、P1-03、P1-04**：前端认证/工作区状态与后端一致；项目生命周期并发缺口关闭；JWT 密钥配置 fail-closed；这些修复具有自动化回归。
3. **验证证据补足**：在 Docker 或 CI 环境真跑通过 `./mvnw -B verify`（PG 12 + Redis 2 不再跳过），前端 test/typecheck/lint/build/E2E 通过；如果 CI 实际执行仍失败，必须先修。
4. **W6 自身阻断项**（P1-05、P1-06）进入第六周后作为第一批任务处理，修复前不得做生产部署验收。
5. P2/P3 可排期，但 P2-06（缓存撤销窗口）、P2-08（访问撤销残留）与 P2-02（Outbox 可靠性）建议在第六周前半段完成，否则 W6 的部署/演示不能代表真实系统质量。

### 12.3 最终判断口径

按本次审查的判定标准：

- 前五周功能没有全部达到“功能完整、业务闭环、权限安全、事务一致、自动化验证通过”；主体实现真实，但尚不能判为“均已完成”。
- 六条业务链路 A/C/E 主路径有真实证据，A/B/D/F 存在前端或安全的闭环缺口；E2E 的 2/2 通过只证明当前 happy path，不覆盖 P0 和多个 P1。
- 进入第六周的目标应从“继续加功能”改为“先关闭 P0/P1、补齐可验证证据、再做部署交付”；这是进入第六周前的最小质量门。
