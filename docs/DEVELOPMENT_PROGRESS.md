# TeamFlow 开发进度记录

> 用途：逐日记录任务完成状态、测试证据与阻塞项，对应 `TeamFlow_42天逐日开发实施计划.md`。
> 更新规则：每天收尾时追加/更新当日行；测试证据必须可复现；阻塞项写明影响与临时方案。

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
| Day 33 | 前端单测 | 完成 | 通知 Store、文档/任务/项目 API、工作区与认证 Store | 17 个 Vitest | 组件级状态未覆盖 |
| Day 34 | Playwright E2E | 完成 | 注册/邀请/项目/任务/看板实时同步/评论通知/文档检索/VIEWER/审计闭环 | Chromium 本地 2/2 通过 | 未接入 CI；依赖本机 PostgreSQL/Redis |
| Day 35 | 性能基线 | 完成 | 10k 任务/10k 文档种子、k6 20 VU 60 秒混合场景、EXPLAIN | P95 99.18 ms、失败率 0% | 仅 60 秒单实例，未采集 CPU/内存 |

### 第五周门禁（已达成）

- 已达成：数据库/安全/并发/实时/前端自动化测试全部通过；无未解决高危权限或一致性问题。
- Playwright 主流程与 k6 性能基线已完成；报告与已知限制见 docs/PERF_BASELINE.md。
- 遗留：Playwright 未接入 CI；k6 仅 60 秒本机基线；E2E 发现的文档页直达角色缺失问题已修复（DocumentsView 使用 ensureLoaded）。

| 项 | 影响 | 临时方案 |
|---|---|---|
| Windows 未安装 Docker | Testcontainers 集成测试无法执行 | 使用本地 PostgreSQL 17 容器（WSL）做端到端验证 |
| Playwright 浏览器未安装 | 前端 E2E 未运行 | 依赖 Vitest + 接口端到端 |
| 端到端脚本未入库 | CI 不覆盖接口契约 | 计划随 Day 09 一并提交 `scripts/` 或转为 MockMvc |

## 每日记录模板

```text
Day NN｜日期：任务名称
- 今日完成：
- 验证方式与结果：
- 提交：
- 遗留问题与明日计划：
```
