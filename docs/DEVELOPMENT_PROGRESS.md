# TeamFlow 开发进度记录

> 用途：逐日记录任务完成状态、测试证据与阻塞项，对应 `TeamFlow_42天逐日开发实施计划.md`。
> 更新规则：每天收尾时追加/更新当日行；测试证据必须可复现；阻塞项写明影响与临时方案。

## 审计整改阶段（2026-12-14 提前启动；计划窗口 2026-12-15 至 2027-01-29，进行中）

> 依据：[PROJECT_FUNCTION_AUDIT.md](PROJECT_FUNCTION_AUDIT.md)
> 计划：[PROJECT_REMEDIATION_PLAN.md](PROJECT_REMEDIATION_PLAN.md)
> 状态：R01–R23、P2-19 与 G1/G2 已提前达成；P3 H01–H05 范围内整改（P3-01～P3-10、P3-12～P3-18）完成；P3-11 随 W6-1 按用户 2026-12-14 指示停止，W6 部署交付与 G3/G4 签收同步停止。
> 以下历史记录不改写；本节按实际执行追加证据。2026-12-14 至 2026-12-15 的验证均为本机真实运行结果。
> 后续技术债：跨模块 Mapper 依赖已清零（2026-12-15），见“审计整改后技术债收口”。
> 后续功能：产品欢迎页已合入（2026-12-15），前端 66 Vitest、21 条 E2E；欢迎页 6/6 通过，合入后全量 E2E 待复跑。

| 日期/编号 | 计划任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| 2026-12-14（提前）/ R01 | P0-01 | 已完成 | `NotificationService.createFromEvent` 返回实际收件人；`OutboxPublisher` 只向实际收件人推送 | `NotificationServiceTest`、`OutboxPublisherTest`、真实容器 STOMP 移除成员用例 | — |
| 2026-12-14 / R02–R03 | P1-01、P2-07 | 已完成 | 前端统一会话协调器与单飞刷新，HTTP/认证共用、失败清空并跳登录；刷新令牌族 advisory lock 与 5 秒重用宽限；修复 E2E 发现的初始公开路由误跳登录 | 前端 session/http/httpSession/stomp/router 测试；`RefreshTokenServiceTest`；`AuthWorkspaceIntegrationTest`；E2E 最终 15/15 | — |
| 2026-12-14 / R04 | P1-02 | 已完成 | workspace store 增加 upsert/ensureLoaded；切换详情路由不丢上下文；新建/接受邀请后刷新 | `workspace.spec.ts`、`AuthWorkspaceIntegrationTest`、E2E | — |
| 2026-12-14 / R05 | P1-03 | 已完成 | 项目生命周期行锁；任务写操作持父项目共享锁；任务详情/历史校验父项目；软删除子项 | 集成生命周期并发用例（含 `FOR UPDATE` 阻塞） | — |
| 2026-12-14 / R06 | P1-04 | 已完成 | 移除默认 dev profile 与 JWT 默认密钥；prod 缺密钥/复用开发密钥启动失败；`ProductionSecurityGuard`；`.env.example`/README | 安全守卫单测、本机 `mvn verify` | — |
| 2026-12-14 / R07 | P1-05、P1-06 | 已完成 | Nginx 精确 `/ws`、可信转发头；WebSocket origin 必填禁通配；登录/注册限流按 IP 与归一化账号双维度、可配置 | `AuthControllerValidationTest`、Redis 限流测试、部署文档/WSS 配置检查 | — |
| 2026-12-14 / R08 | P2-01、P2-09 | 已完成 | 过期邀请过滤与创建前撤销；接受 API 改 JSON body token，前端链接改 fragment，旧路径移除 | `InvitationServiceTest`、集成邀请用例、E2E 邀请链接 | — |
| 2026-12-14 / R09–R10 | P2-02 | 已完成 | Outbox 租约/V7 迁移、CAS 发布/重试、DEAD 状态、错误截断、事务后 STOMP 推送；死信查询/重放脚本 | `OutboxPublisherTest`、租约失效/重试集成用例 | — |
| 2026-12-14 / R11 | P2-03、P2-04 | 已完成 | 同列重排使用 `TASK_REORDERED` 不生成通知；重排递增 version | 任务服务/集成回归 | — |
| 2026-12-14 / R12 | P2-05、P2-12 | 已完成 | 移除成员清空负责人并递增 version、写审计/Outbox、V8 清理历史；文档/评论删除权限统一，VIEWER 历史作者 403 | 成员/任务/文档/评论单测及集成用例 | — |
| 2026-12-14 / R13 | P2-11 | 已完成 | 工作区/成员行锁；转让与移除用数据库最新角色；owner_id 条件更新 | 并发转让/移除集成用例 | — |
| 2026-12-14 / R14–R15 | P2-06、P2-08 | 已完成 | 授权直接读数据库（缓存不再作为授权事实）；Access Token 增加 sid 令牌族，登出/撤销/禁用/删除即时 401；WS 关闭；通知查询过滤活跃成员与未删工作区 | `WorkspaceAccessTest`、`JwtSessionValidator`、`StompAuthInterceptorTest`、容器集成 | — |
| 2026-12-14 / R16 | P2-10 | 已完成 | 工作区 CRUD、成员、邀请、任务 old/new 审计；已删除工作区仅最后 OWNER 可查 | 审计服务/集成用例 | — |
| 2026-12-14 / R17–R18 | P2-13、P2-17、P2-18 | 已完成 | 账号与安全页、会话撤销、审计页、工作区编辑；统一错误映射；文档 409 保留本地草稿 | 前端 errors/users/api 测试、E2E 账号/审计/冲突/关联断言 | — |
| 2026-12-14 / R19 | P2-14、P2-15 | 已完成 | 搜索真实语料、计划/GIN 边界验证；列表/搜索仅投影 `LEFT(content_md, 1200)` | 中英文/数字/特殊字符搜索、EXPLAIN、摘要边界集成用例 | — |
| 2026-12-14 / R20 | P2-16 | 已完成 | Redis 限流 Lua 原子窗口与 TTL 修复；Redis 不可用降级本机固定窗口 | `LocalRateLimiterTest`、Redis 真实容器测试、并发用例 | — |
| 2026-12-14 / R21 | P2-19（后端/CI） | 已完成 | 新增 `ControllerContractTest`（10 个 MockMvc 用例，覆盖非认证 Controller 校验、分页、当前主体传递）；并发、事务回滚、CSRF 负例、WS 移除、缓存失效均有自动化证据；CI 加入容器测试跳过断言检查 | 单元 192、容器 40、默认 verify 232 tests / 0 skipped；CI 工作流已更新但未在本机实跑 | — |
| 2026-12-14 / R22 | P2-19（前端/覆盖率） | 已完成 | E2E 扩展为核心闭环、文档、通知、权限与会话、冒烟、UX 6 个文件共 15 条；共享 cleanup fixture 用 try/finally 清理；补角色调整、401 刷新恢复、服务端撤销回登录、文档冲突、任务-文档实时关联、文档 UI 创建/检索、搜索/关联文档打开、文档中心实时刷新、归档项目只读、通知分页/实时刷新/失败提示、404/403、键盘看板与响应式；补恶意 Markdown 与安全头配置测试 | Vitest 57/57、E2E 15/15、lint/typecheck/build、逻辑层行覆盖率 80.0% | — |
| 2026-12-14 / R23 | G2 | 提前达成 | 全量 `./mvnw -B verify` 232 tests / 0 skipped；P0/P1/P2 关闭证据、前后端校验、E2E、覆盖率报告已收口；G2 技术门槛提前通过 | 见下节 | W6/G3/G4/P3-11 按用户指示停止；P3 H05 后续已完成 |

### 2026-12-14 验证证据

- 后端单元 + 覆盖率：`./mvnw -B -Pcoverage clean verify`，192 tests / 0 failures / 0 skipped，BUILD SUCCESS；JaCoCo 行覆盖率 75.35%（1736/2304）。
- 后端真实容器回归：`AuthWorkspaceIntegrationTest` 35、`RedisMemberRoleCacheTest` 2、`RateLimitServiceRedisTest` 3，共 40 tests / 0 failures / 0 errors / 0 skipped，Maven BUILD SUCCESS。
- 后端默认构建：`./mvnw -B verify`（无 coverage profile，含真实 Docker/Testcontainers 用例），232 tests / 0 failures / 0 errors / 0 skipped，BUILD SUCCESS。
- 前端：`npm run typecheck`、`npm run lint`、`npm run test:coverage`（57 tests，逻辑层行覆盖率 80.0%，门槛 70%）、`npm run build`、`npm run check:bundle` 均通过；新增恶意 Markdown 消毒、Nginx 安全头与分包预算校验。
- E2E：Playwright 15/15 通过（核心闭环、文档 UI 创建/检索、文档中心实时刷新、搜索/关联文档打开、文档冲突、任务-文档实时关联、归档项目只读、通知分页/实时刷新/失败提示、404/403、键盘看板与响应式、角色管理/VIEWER/审计、服务端撤销会话、401 刷新恢复、登录页冒烟）；初跑发现未登录打开 `/register` 时被会话过期事件误跳 `/login`，已修复并复跑。
- 新增 MockMvc：`AuthControllerValidationTest`（11）、`DocumentControllerRateLimitTest`（2）、`ControllerContractTest`（10）；新增 `ModuleBoundaryTest`（ArchUnit 2 条规则），其中并发、事务回滚、CSRF 负例、WS 移除、缓存失效的交叉证据见 [TESTING.md](TESTING.md) 14.1 节。
- 环境说明：容器测试经 WSL `redis` 内 Docker + Testcontainers；E2E 复用了本机 Vite 5173，并使用当前代码构建的后端 jar（8080）。CI 的 no-skip/coverage 工作流变更尚未在 GitHub Actions 实跑。

### 阶段门禁（2026-12-14 提前记录）

| 门禁 | 结论 | 证据 |
|---|---|---|
| G1 关键技术门禁 | 提前达成 | P0-01、P1-01～P1-04 关闭；真实容器回归 40/40；默认构建 232 tests / 0 skipped；GitHub Actions 工作流已配置跳过断言检查（未在 GitHub 实跑） |
| G2 W6 准入门禁 | 提前达成 | P0/P1/P2（P2-01～P2-19）全部关闭；真实 PG/Redis 集成 40 个用例 0 跳过；前端 57 个单测、15 个 E2E 与构建通过；无已知未关闭 P0/P1/P2 缺陷 |
| G3 发布候选门禁 | 已停止 | 用户 2026-12-14 指示停止 W6 部署交付与 G3 签收；不纳入本次关闭条件 |
| G4 最终完善门禁 | 已停止 | 用户 2026-12-14 指示停止 G4 签收；不纳入本次关闭条件 |

## P3 交付后完善（H01–H05，2026-12-14～15 提前实施）

| 日期/编号 | 问题 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| 2026-12-14 / H01 | P3-01 | 已完成 | 五种通知类型均有生产者：邀请接受通知 OWNER 与邀请创建人、角色变更通知受影响成员；评论通知移除 `excerpt` 与正文；V9 清理历史通知/待投递 Outbox 摘录；新增 DB CHECK 枚举契约校验 | `InvitationServiceTest`、`MemberServiceTest`、`CommentServiceTest`、`OutboxPublisherTest`；集成邀请/角色通知、评论摘要断言、枚举 CHECK 断言 | — |
| 2026-12-14 / H01 | P3-02 | 已完成 | 审计 changes 改为 action 级白名单；未知 action 丢弃字段；递归 Map/Iterable/数组/POJO；新增敏感 key 变体与值模式脱敏，限制深度/集合/字符串长度 | `AuditServiceTest`（7） | — |
| 2026-12-14 / H01 | P3-04 | 已完成 | 任务/项目/评论/文档删除以条件 UPDATE 影响行数判断，0 行返回 404；并发双删只一次成功；通知生成前复核任务/评论活跃，删除后的待投递事件不生成通知 | Service 单测、`NotificationServiceTest`（5）、集成并发双删与失效事件用例 | — |
| 2026-12-14 / H01 | P3-05 | 已完成 | 归档项目禁止关联/解除任务-文档和删除评论（409）；恢复 ACTIVE 后可写；前端隐藏编辑/评论输入/关联/解除等写入口，保留任务清理删除 | `DocumentServiceTest`（11）、`CommentServiceTest`（9）、集成归档/恢复用例、E2E 归档项目只读 | — |
| 2026-12-14 / H02 | P3-03 | 已完成 | 任务列表自定义排序追加 `id ASC`；priority/status 改用 CASE 业务 rank，避免字符串字典序与分页漂移 | `TaskServiceTest`（15）、集成 `taskSortUsesBusinessOrderAndStableIdWithPagination` | — |
| 2026-12-14 / H02 | P3-06 | 已完成 | V11 增加 `(workspace_id, document_id)` 反向索引；link/unlink 仅在真实插入/删除时写审计与 `TASK_DOCUMENT_LINKED`/`UNLINKED` 事件；软删关联保留但过滤，提供运维孤儿报表 | `DocumentServiceTest`（12）、集成 `taskDocumentLinkEventsAreBroadcastAndAuditOnlyOnRealChanges`、集成索引计划、E2E 任务-文档实时关联、`deploy/scripts/task-document-orphan-report.sql` | — |
| 2026-12-14 / H02 | P3-07 | 已完成 | V11 用户时间/未读部分索引；前端通知分页 30 条+加载更多、抽屉打开时收到推送重新加载、已读/加载失败提示；未读计数以服务端为准 | 通知 store 单测（4）、集成 `associationAndNotificationQueriesUseExpectedIndexes`、E2E 通知分页/实时刷新/失败提示 | — |
| 2026-12-14 / H02 | P3-08 | 已完成 | 项目 owner 固定等于 creator；V10 回填历史数据并加 `owner_id NOT NULL`、用户外键与 `owner_id = created_by` 约束；前端类型收紧为非空；工作区转让不改项目 owner | 集成数据库约束断言（owner 值、非法 owner 更新拒绝、迁移数 11）、API/技术设计/ADR/ER 更新 | — |
| 2026-12-14 / H02 | P3-09 | 已完成 | 明确项目缓存未实现、不纳入 MVP；技术设计第 11 节改为实际 Redis Key，移除项目缓存/rbac/presence 建议清单并标注未来评审条件 | 文档对照；无项目缓存实现，不把缓存配置算作功能 | — |
| 2026-12-14 / H03 | P3-12 | 已完成 | 新增 UTF-8 字节长度 Bean Validation；注册/登录密码超过 72 字节在控制器前返回 400，服务层同样拦截，避免 BCrypt 异常落 500；注册维持 8–64 字符与字母数字规则 | `AuthControllerValidationTest`（11）、`AuthServiceTest`（8）、集成 `passwordOverBcryptByteLimitReturns400WithoutInternalDetails` | — |
| 2026-12-14 / H03 | P3-13 | 已完成 | 统一转让契约：只接受 `userId`，原 OWNER 固定降为 ADMIN，目标固定升为 OWNER；非成员 404、自我转让 409；API/技术设计/ADR 同步 | `WorkspaceServiceTest`、集成 `ownershipTransferUsesFixedAdminDemotionAndHiddenNonMember` | — |
| 2026-12-14 / H03 | P3-15 | 已完成 | 引入 ArchUnit 1.3.0；`ModuleBoundaryTest` 禁止 Controller 访问 Mapper，并用显式清单冻结 20 条存量跨模块 Mapper 只读依赖，只允许减少不允许新增 | `ModuleBoundaryTest`（2 条规则）通过；技术设计/ADR 记录边界策略 | — |
| 2026-12-14 / H03 | P3-16 | 已完成 | Markdown 渲染抽为 `renderMarkdown`（marked + DOMPurify）并禁止危险标签/属性；文档页统一走该入口；Nginx 增加 CSP、X-Content-Type-Options、X-Frame-Options；补恶意输入与安全头测试 | `markdown.spec.ts`（2）、`securityHeaders.spec.ts`（1）；前端 57/57 通过；`docs/DEPLOYMENT.md`/ADR 同步 | — |
| 2026-12-15 / H04 | P3-10 | 已完成 | 文档与实现对齐：任务历史 API 对已删资源返回 404、内存 Presence 改为未实现、CSP 放宽项按实际记录、API 补齐任务-文档查询路由与响应说明、README 测试命令、测试计数、登出认证/幂等契约、历史阻塞项与 k6 结果待复核说明 | 文档对照；`logoutRevokesRefreshToken` 验证有效 Bearer+CSRF 登出与令牌族失效；无实现功能漂移残留 | — |
| 2026-12-15 / H04 | P3-14 | 已完成 | 新增 404/403 页面与路由；未知路由不再回首页；项目/工作区/审计页区分 403/404 与可重试错误；搜索和任务关联文档标题可点击打开文档；文档中心消费文档事件并保留本地草稿；看板补 dragend、键盘 Alt+←/→ 移动、ARIA 与响应式横向滚动 | E2E 15/15（含文档/关联打开、文档中心实时刷新、404/403、UX 键盘与 375/768/1440 宽度）；`npm run typecheck/lint/build` | — |
| 2026-12-15 / H04 | P3-17 | 已完成 | Vite/Rolldown 分包：Element Plus、Vue/Pinia/Router、Markdown vendor chunk；入口 1,117.51 kB 降至 96.31 kB；Element Plus 989.48 kB 作为显式 vendor 预算；新增 `check:bundle` 预算脚本与技术设计 13.2 | `npm run build` 无未知大包告警；`npm run check:bundle` 通过；入口/非 vendor 单 chunk 预算 150 kB、Element Plus 预算 1,000 kB | Element Plus 仍为全量引入，树摇优化列为后续技术债 |
| 2026-12-15 / H05 | P3-18 | 已完成 | 隔离环境重跑 5 分钟 20 VU k6：独立 PG 5433 / Redis 6380 / 后端 8081，10k 任务+10k 文档；0/5,904 请求失败、检查 100%、P95 62.66ms、退出码 0；解决 k6 summary-export Rate 阈值误报（规范化脚本+原始标记留痕）；E2E 连续两次 15/15、活跃 E2E 工作区残留为 0 | `perf/k6/result.json`（阈值重算 true）、`result-h05-raw.json`、`h05-run.txt`、`h05-meta.json`、`h05-query-plan.sql`、`result-legacy-2026-12-14.json`；两次 Playwright 运行 15/15 后开发库 E2E 活跃工作区 0 | 基准为单机/5 分钟，不是 SLA；Element Plus vendor 仍为后续优化 |

## 审计整改后技术债收口（2026-12-15）

| 日期 | 任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| 2026-12-15 | 跨模块 Mapper 依赖清零 | 完成 | 原 20 条冻结依赖全部迁移为 7 个模块 API 接口：`UserModuleApi`、`ProjectModuleApi`、`TaskModuleApi`、`MemberModuleApi`、`AuthSessionModuleApi`、`CommentModuleApi`、`DocumentModuleApi`；14 个调用方改为注入模块接口；`MyBatisConfig` 只扫描显式 `@Mapper`；`ModuleBoundaryTest` 移除历史例外清单 | `mvn -B clean verify`：240 tests / 0 failures / 0 errors / 0 skipped（含 40 个真实容器用例）；单元 + 覆盖率：200 tests / 75.82%（1781/2349）；`ModuleBoundaryTest` 2 条规则、跨模块 Mapper 例外 0；新增 `*ModuleApiImplTest`（7）与 `MyBatisConfigTest`（1）；集成上下文验证无重复 Bean | — |

## 后续功能：产品欢迎页（2026-12-15）

| 日期 | 任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| 2026-12-15 | 产品欢迎页与入口分流 | 完成 | 新增独立欢迎页、开场动效、Mega Menu、功能/安全/使用指南区块；根路径按登录态分流到欢迎页或工作区；登录/注册页增加欢迎页入口 | 前端 `typecheck`、`lint`、`test:coverage`（66 tests / 22 files，核心逻辑层行覆盖率 79.94%）、`build`、`check:bundle` 通过；欢迎页 E2E 6/6 通过；欢迎页合入前的完整 E2E 回归为 15/15，合入后共 21 条待全量复跑 | 合入后全量 E2E 待复跑；历史文档中的 57 Vitest / 15 E2E 为合入前记录 |

## 第一周（2026-12-14 至 2026-12-20）

| 日期 | 计划任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| Day 01 | 技术决策与文档基线 | 基本完成 | 五份文档冲突已修订（Security 7.1.x、MyBatis 表述、Testcontainers 坐标、409、Dockerfile 路径、相对链接）；决策以 `docs/ADR.md` 归档 | 文档审查 + 提交 `8a4128c` | 依赖清单的“必需/可选”标注仍待补全 |
| Day 02 | 仓库与工程骨架 | 完成 | 后端 75 个源文件、Maven Wrapper、配置分层；前端 Vue3+TS+Vite+Element Plus+Pinia+Router+Axios+ESLint+Vitest | `mvnw verify`、`npm run build` 通过 | — |
| Day 03 | 数据库与首批迁移 | 完成 | `V1__init.sql` 14 张表、复合外键、部分唯一索引、软删除；`V2__workspace_single_owner.sql` 补单一 OWNER 约束 | 真实 PG 17 空库执行 + 跨租户约束反向验证 | ER 图见 `docs/ER.md` |
| Day 04 | 后端公共基础设施 | 完成 | 统一响应/异常/校验、TraceId Filter、分页 DTO 与排序白名单、异常与 TraceId 组件测试 | `GlobalExceptionHandlerTest`、`TraceIdFilterTest`、`PageQueryTest`、`SortWhitelistTest` | 分页在 Day 09 项目列表落地 |
| Day 05 | 注册、登录与 JWT | 完成 | 注册/登录、BCrypt、JWT HS256、Security 过滤链 | `AuthServiceTest`、`AccessTokenServiceTest`、端到端 21 项 | 接口级 MockMvc 测试待补 |
| Day 06 | Refresh Token 与会话 | 完成 | 轮换、令牌族重放检测（独立事务撤销）、会话列表/撤销、CSRF | `RefreshTokenServiceTest`、端到端含并发/重放/登出用例 | 并发场景为单测模拟，无 Testcontainers 级验证 |
| Day 07 | 工作区与第一周验收 | 完成 | 工作区 CRUD、创建事务写 OWNER、`WorkspaceAccess` 权限判定、注册页、工作区切换 store | `WorkspaceServiceTest`、端到端 28 项 | Playwright E2E 未跑（缺浏览器） |
| Day 08（W2） | 成员/邀请/转让 | 完成（提前） | 成员角色规则、邀请生命周期、所有权转让 | `MemberServiceTest`、`InvitationServiceTest`、端到端 28 项 | — |

### 第一周门禁核对

| 门禁项 | 结论 | 说明 |
|---|---|---|
| 后端与前端可运行 | 通过 | `mvnw verify`、`npm run build` 均通过 |
| 认证与会话刷新 | 通过 | 单测 + 真实环境端到端 |
| 工作区创建与租户边界 | 通过 | 单测 + 跨租户 404/403 端到端 |
| 自动化测试入库 | 通过 | 65 个本地可执行测试 + 3 个 Testcontainers 集成测试（本地跳过、CI 执行）；`./mvnw verify` 汇总 68 个、本地 3 skipped |

## 第二周（2026-12-21 至 2026-12-27）

| 日期 | 计划任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| Day 08 | 成员管理、邀请、转让 | 完成（提前） | 角色规则、邀请生命周期、所有权转让 | 单测 13 个 + 端到端 28 项 | — |
| Day 09 | 项目数据模型与后端 CRUD | 完成 | 分页列表/状态筛选、创建/更新/归档/删除、删项目级联软删任务、V3 索引 | `ProjectServiceTest`（5） | — |
| Day 10 | 项目管理前端 | 完成 | 项目列表、创建/编辑/归档/删除、分页与筛选 | 前端 Vitest（项目 API/权限） | — |
| Day 11 | 任务数据模型与领域规则 | 完成 | Task 实体/Mapper、状态与优先级约束、position/version 字段 | 枚举契约测试、集成测试 | — |
| Day 12 | 任务 CRUD 后端 | 完成 | 创建/列表/详情/更新/删除、负责人成员校验、排序白名单 | `TaskServiceTest`（8） | — |
| Day 13 | 看板前端与状态机 | 完成 | 五列看板、拖拽、任务弹窗、历史抽屉、非法转换提示 | 集成测试 + 端到端 | — |
| Day 14 | 拖拽排序、乐观锁、验收 | 完成 | move API、版本冲突 409、advisory lock、列内重排 | 单测 + 集成测试 + 端到端 19 项 | 已补：并发集成测试（同版本双请求只有一个成功） |

### 第二周门禁核对

| 门禁项 | 结论 | 说明 |
|---|---|---|
| 项目 CRUD 与权限 | 通过 | MANAGER+ 管理项目，MEMBER/VIEWER 只读 |
| 任务 CRUD、状态机、历史 | 通过 | 非法转换 409，历史仅记录成功变更 |
| 拖拽排序与乐观锁 | 通过 | 版本冲突 409，列内重排有单测与集成测试 |
| 自动化测试入库 | 通过 | 89 个测试（CI 执行 5 个集成测试）+ 10 个前端单测 |

### 第二周审查与修复（2026-12-14）

| 级别 | 问题 | 处理 |
|---|---|---|
| P1 | 非法枚举/路径/分页参数返回 500 | 新增类型转换与缺参处理，统一 400，并补 3 个 MockMvc 用例 |
| P2 | 看板页直达时角色上下文缺失，按钮被隐藏 | 工作区 store 增加 `ensureLoaded`，并补单测 |
| P2 | 项目列表切换筛选后页码不重置 | 筛选变化时回到第一页 |
| P3 | 看板最多加载 100 条任务 | 前端按页拉取全量任务（最多 50 页）并补单测 |
| P3 | PUT 更新任务隐式重置 priority | 改为 `priority` 必填，省略返回 400；API 文档注明全量语义 |
| P3 | 归档项目是否允许删除任务未定义 | 明确允许 MANAGER 及以上删除并写入 ADR-015，补单测 |
| P3 | 缺少真正的并发测试 | 新增集成测试：同版本双请求并发移动，断言 200/409 |

## 第三周（2026-12-28 至 2027-01-03）

| 日期 | 计划任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| Day 15 | 任务评论 | 完成 | 评论分页/创建/删除、软删除占位、作者或 ADMIN+ 删除 | `CommentServiceTest`（5）+ 端到端 13 项 | — |
| Day 16 | Outbox 基础 | 完成 | 事件模型、业务同事务追加、PENDING/PUBLISHED/DEAD | 事务回滚集成测试 | — |
| Day 17 | 投递器与通知幂等 | 完成 | SKIP LOCKED 领取、退避重试、通知唯一约束、通知 API | `OutboxPublisherTest`（2）+ 集成测试 | — |
| Day 18 | STOMP 连接认证 | 完成 | `/ws`、CONNECT JWT、Principal 建立与拒绝日志 | `StompAuthInterceptorTest`（7） | — |
| Day 19 | 订阅/发送鉴权与推送 | 完成 | 工作区成员校验、`/app/**` 白名单、topic 与用户队列 | WebSocket 端到端 6 项 | — |
| Day 20 | 前端实时与断线恢复 | 完成 | STOMP 客户端、通知铃铛、评论抽屉、重连后快照刷新 | lint/typecheck/unit/build | 无浏览器自动化 |
| Day 21 | 双用户联调与验收 | 完成 | 评论、通知、实时事件、跨租户拒绝 | 端到端 13 + 6 项 | — |

### 第三周门禁核对

| 门禁项 | 结论 | 说明 |
|---|---|---|
| 评论权限与占位 | 通过 | 非成员 404；作者/ADMIN+ 可删；删除后返回占位 |
| Outbox 原子性与重试 | 通过 | 业务回滚不残留事件；失败退避，超限 DEAD |
| 通知幂等与越权 | 通过 | 重复投递不增加通知；他人通知标记已读 404 |
| STOMP 鉴权 | 通过 | 无效 Token 拒绝；跨租户订阅拒绝；客户端不可向 topic 广播 |
| 实时数据一致性 | 通过 | 事件驱动 REST 重新拉取，重连后主动刷新快照 |

### 第三周审查与修复（2026-12-14）

| 级别 | 问题 | 处理 |
|---|---|---|
| P1 | 被移除成员仍收到新通知 | 通知投递前校验成员身份，跳过非成员；补单测 |
| P1 | 被移除成员的旧 STOMP 订阅继续收事件 | 新增会话注册表，移除成员时关闭其会话；定时关闭 Token 过期会话；补单测 |
| P1 | Outbox 数据库异常时重试计数不递增 | 领取/投递/失败标记拆分为独立事务，投递失败用独立事务更新重试；补集成测试（触发器强制数据库失败） |
| P2 | 归档项目仍可发表评论 | 评论创建校验项目状态，归档返回 409；补单测 |
| P2 | Token 刷新后 STOMP 仍用旧 Token | `beforeConnect` 每次注入当前 Token，Token 变化重连 |
| P2 | WebSocket 不校验 Token 过期 | 会话登记 Access Token 过期时间，定时任务关闭过期会话 |
| P2 | WebSocket 允许来源默认 `*` | 默认收敛到本地开发地址，生产用 `APP_WEBSOCKET_ALLOWED_ORIGINS` 显式配置 |

### 第三周 P3 收尾（2026-12-14）

| 问题 | 处理 |
|---|---|
| 评论固定 100 条截断 | 前端新增 `listAllComments` 分页拉全量（最多 50 页），补单测 |
| `/user/queue/workspace-events` 文档声明未实现 | API.md 标注为保留目的地，工作区事件统一走 topic |
| 每个任务事件整板重新拉取 | 300ms 合并刷新，避免高频事件请求风暴 |
| 重连与首次加载重复请求 | `hasLoaded` 标记，首次连接不重复拉取，仅重连后补快照 |
| Outbox 在数据库事务内发送 STOMP | 记录 ADR：Simple Broker 为内存入队；外部 Relay 需拆分事务/独立投递进程 |

## 第四周（2027-01-04 至 2027-01-10）

| 日期 | 计划任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| Day 22 | 文档 CRUD 后端 | 完成 | 文档分页/创建/详情/更新/软删除、长度校验、审计与 Outbox | `DocumentServiceTest`（6）+ 集成测试 | — |
| Day 23 | 文档中心前端 | 完成 | 文档列表、Markdown 编辑/预览（marked + DOMPurify）、权限态 | 文档 API Vitest | 无浏览器 E2E |
| Day 24 | 任务文档关联 | 完成 | 关联/解除接口、复合外键、任务抽屉展示与操作、重复操作幂等 | 集成测试 + 端到端 | — |
| Day 25 | 中文搜索 POC | 完成 | pg_trgm + ILIKE 语料验证、EXPLAIN、限制记录 | docs/SEARCH_POC.md | 大数据量性能未承诺 |
| Day 26 | 搜索服务与前端 | 完成 | 工作区隔离、q 长度/通配符处理、搜索页、60 次/分钟限流 | `SearchServiceTest` + 集成测试 | — |
| Day 27 | 审计日志 | 完成 | 审计写入（成员/邀请/项目/任务/文档）、敏感字段过滤、OWNER/ADMIN 查询 | `AuditServiceTest` + 集成测试 | — |
| Day 28 | 缓存与限流 | 完成 | 成员角色缓存 TTL + 主动失效；搜索限流；端到端角色变更即时生效 | 端到端 + 缓存 Key 验证 | 无独立 Redis 集成测试类 |

### 第四周门禁核对

| 门禁项 | 结论 | 说明 |
|---|---|---|
| 文档 CRUD 与租户隔离 | 通过 | 非成员 404；软删除后 404；列表过滤 |
| 任务文档关联 | 通过 | 复合外键 + 服务层双校验；重复关联/解除幂等 |
| 搜索能力与限制 | 通过 | 中文部分匹配可复现；限制写入 POC 与 ADR |
| 审计与权限 | 通过 | OWNER/ADMIN 可读，MEMBER 403；敏感键过滤 |
| 缓存与限流 | 通过 | 角色变更立即生效；搜索 60 次/分钟，429 + Retry-After |

### 第四周审查与修复（2026-12-14）

| 级别 | 问题 | 处理 |
|---|---|---|
| P1 | 缓存失效在事务提交前，存在旧角色回填窗口 | 新增 `evictAfterCommit`：立即删一次 + 提交后再次删除；补单测 |
| P2 | 同列排序被误记为 `TASK_STATUS_CHANGED` | 改为 `TASK_REORDERED`，仅真实状态变化写状态审计；补单测 |
| P2 | 搜索限流阈值硬编码 | 改为 `app.rate-limit.search-per-minute`（默认 60）；补控制器单测 |
| P2 | 缺少真实 Redis 缓存测试 | 新增 Redis Testcontainers 测试（命中、失效、TTL、Key 隔离）与 afterCommit 单测 |
| P2 | 文档更新无并发保护 | `documents.version` 乐观锁（V5）；更新带版本，冲突 409；前端冲突后加载最新版；补单测与实测 |

### 第四周 P3 收尾（2026-12-14）

| 问题 | 处理 |
|---|---|
| 未使用的 `idx_document_search_fts` | V6 迁移删除，POC/ADR 同步说明 |
| 列表/搜索返回完整正文 | 新增 `DocumentSummaryDto`（含 160 字摘要），详情接口才返回 `contentMd`；前端按需加载 |
| 审计嵌套对象脱敏 | `AuditService` 改为递归脱敏，补嵌套敏感 key 测试 |
| 文档编辑未保存丢失 | 增加 dirty 标记、切换/新建/路由离开确认、`beforeunload` 提示 |
| 任务抽屉文档下拉过期 | 每次打开重新加载工作区文档；订阅 `/topic/workspaces/{id}/documents` 实时刷新 |
| 搜索校验顺序 | 先校验 q 再限流，非法查询不消耗配额；补控制器单测 |
| Redis 故障日志刷屏 | 缓存告警 30 秒节流 |
| `CREATE EXTENSION` 部署要求 | DEPLOYMENT.md 增加 pg_trgm 权限与预装说明 |

## 当前阻塞与风险

## 第五周（2027-01-11 至 2027-01-17）

| 日期 | 计划任务 | 状态 | 完成内容 | 测试证据 | 遗留 |
|---|---|---|---|---|---|
| Day 29 | 数据库集成测试 | 完成 | 迁移/索引断言、复合外键、唯一约束、软删除、事务一致性 | PostgreSQL Testcontainers 12 项 | — |
| Day 30 | 安全回归 | 完成 | 五角色矩阵、跨租户 404、未认证 401、伪造 assignee、邀请撤销/过期、降级即时生效 | 集成测试 + 端到端 | 并发刷新令牌未单测 |
| Day 31 | 并发一致性 | 完成 | 8 任务并发移动、双 Worker Outbox 领取 | 集成测试 | 未做多实例压测 |
| Day 32 | WebSocket/STOMP | 完成 | CONNECT 鉴权、跨租户订阅拒绝、SEND 拒绝、用户队列通知 | JDK WebSocket 集成测试 | 断线恢复 UI 未自动化 |
| Day 33 | 前端单测 | 完成 | 通知 Store、文档/任务/项目 API、工作区与认证 Store、任务更新/移动与文档版本载荷 | 21 个 Vitest | 组件级状态未覆盖 |
| Day 34 | Playwright E2E | 完成 | 注册/邀请/项目/任务/真实拖拽实时同步/评论通知/文档检索/VIEWER/审计闭环 | Chromium 本地 2/2 通过；CI 新增 e2e job | 本地依赖 dev 数据库 |
| Day 35 | 性能基线 | 完成 | 10k 任务/10k 文档种子、k6 20 VU 5 分钟混合场景、EXPLAIN | P95 82.84 ms、失败率 0% | 单实例，未采集 CPU/内存 |

> P3-18 已在 H05 完成隔离复核：Day 35 的旧性能数字保留在历史记录和 `perf/k6/result-legacy-2026-12-14.json` 中，当前规范结果见 `docs/PERF_BASELINE.md` 与 `perf/k6/result.json`。

### 第五周门禁（已达成）

- 已达成：数据库/安全/并发/实时/前端自动化测试全部通过；无未解决高危权限或一致性问题。
- Playwright 主流程与 k6 性能基线已完成；报告与已知限制见 docs/PERF_BASELINE.md。
- 已补：Playwright 浏览器路径写入用户环境变量并新增 CI `e2e` job；k6 完成 5 分钟基线；E2E 发现的文档页直达角色缺失已修复。

### 第五周审查与修复（2026-12-14）

| 级别 | 问题 | 处理 |
|---|---|---|
| P1 | application*.yml 硬编码数据库/Redis 凭据 | 基础配置改回环境变量占位符，本地默认值移入 `application-dev.yml`；生产保持 `prod` profile 环境变量注入 |
| P2 | 计划文档 Day 34/35 同时存在完成与未执行 | 删除过期 `⏳` 行，勾选相应验收清单 |
| P2 | Playwright 浏览器路径未持久化、E2E 未进 CI | 写入用户级 `PLAYWRIGHT_BROWSERS_PATH`，补 README/TESTING 命令；CI 新增 `e2e` job（独立 PostgreSQL/Redis + Chromium） |
| P2 | k6 仅 60 秒、失败率阈值宽松 | 改为 5 分钟实测，阈值收紧为 `<1%`，报告与计划同步 |
| P2 | E2E 使用合成拖拽、VIEWER 断言过宽、数据堆积 | 改为 `dragTo` 真实拖拽、精确 403、结束时软删工作区、配置不再内置凭据 |
| P2 | 前端单测缺少更新/迁移载荷覆盖 | 新增任务更新/移动与文档版本载荷测试，单测增至 21 |
| P2 | STOMP 未覆盖移除成员关闭会话与敏感字段 | 新增成员移除后 1008 关闭断言、事件 payload 敏感词检查、订阅后短等待 |

### 已解决的历史阻塞项（2026-12-14）

| 项 | 当时影响 | 现状 |
|---|---|---|
| Windows 未安装 Docker | Testcontainers 集成测试无法执行 | 已解决：WSL Docker + Testcontainers 真实 PostgreSQL/Redis，40 个容器用例全部执行 |
| Playwright 浏览器未安装 | 前端 E2E 未运行 | 已解决：本机 `D:\TestTools\playwright-browsers`，E2E 已纳入常规验证 |
| 端到端脚本未入库 | CI 不覆盖接口契约 | 已解决：`teamflow-web/e2e/` 已入库并持续扩充，当前 21 条 E2E（含欢迎页 6 条） |

## 每日记录模板

```text
Day NN｜日期：任务名称
- 今日完成：
- 验证方式与结果：
- 提交：
- 遗留问题与明日计划：
```
