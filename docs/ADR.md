# TeamFlow 架构决策记录（ADR）

> 记录已裁决的架构与实现决策。新增或推翻决策时追加编号，不修改历史结论。

## ADR-001 Spring Security 版本由 Boot BOM 管理

- 背景：初版文档写死 7.0.x，与 Boot 4.1.3 BOM 给出的 7.1.3 冲突。
- 决策：统一使用 BOM 管理的 7.1.x，不手工覆盖 Spring 版本。
- 影响：`pom.xml` 不声明 Security 版本；升级 Boot 即升级 Security。

## ADR-002 MyBatis Starter 与核心库版本分离

- 决策：`mybatis-spring-boot-starter` 固定 4.1.0；MyBatis Core 3.5.19、mybatis-spring 4.1.0 由传递依赖决定。
- 影响：文档不再写“MyBatis 4.1.0”，避免把 Starter 版本误认为核心库版本。

## ADR-003 Testcontainers 2.0.5 与新模块坐标

- 决策：使用 BOM 管理的 2.0.5，坐标带 `testcontainers-` 前缀，例如 `org.testcontainers:testcontainers-postgresql`。
- 影响：1.x 的 `org.testcontainers:postgresql` 不得继续使用；Redis 无官方模块，使用 `GenericContainer("redis:7")`。

## ADR-004 非法状态转换返回 409

- 决策：`INVALID_STATE_TRANSITION` 映射 HTTP 409；参数错误仍为 400。
- 影响：错误码表、异常处理、前端提示保持一致。

## ADR-005 租户可见性语义

- 决策：未认证 401；已认证但角色不足且资源可见 403；资源不存在或跨工作区访问 404。
- 影响：非成员一律按 404 处理，避免枚举其他租户资源。

## ADR-006 软删除基线

- 决策：工作区、项目、任务、评论、文档使用 `deleted_at`；查询默认过滤；删除与级联、审计、Outbox 同事务。
- 约束：复合外键目标（如 `workspace_members`）必须保留非部分唯一约束；部分唯一索引只用于非外键目标（如待处理邀请）。
- 影响：删除工作区不物理级联，子资源级联软删；成员移除保留行以维持 `tasks.assignee_id` 外键。

## ADR-007 单一 OWNER 与转让事务

- 决策：每个工作区至多一个有效 OWNER（V2 部分唯一索引兜底）；只有 OWNER 可转让，单事务内同步 `owner_id` 与成员角色，先降原 OWNER 再升新 OWNER。
- 影响：`workspaces.owner_id` 与成员角色的一致性由应用层保证（数据库无法约束跨表一致性）。

## ADR-008 通知幂等

- 决策：`notifications.source_event_id` + `UNIQUE (user_id, source_event_id)`。
- 影响：一条事件对同一用户最多一条通知；若需要多类型通知，改用 `processed_event_consumers` 去重表。

## ADR-009 看板列并发排序

- 决策：按 `(workspace, project, status)` 使用 PostgreSQL 事务级 advisory lock；读取统一 `position ASC, id ASC`。
- 影响：不引入进程内锁，也不要求 `position` 唯一；锁等待超时返回 409。

## ADR-010 TraceId 实现方式

- 决策：Servlet Filter 生成/透传请求级 ID，写入 MDC 与响应头 `X-Request-Id`；只有受信反向代理注入时才沿用外部值。
- 影响：MVP 不引入 Micrometer Tracing；分布式追踪作为后续增强。

## ADR-011 Dockerfile 位置

- 决策：后端 `teamflow-server/Dockerfile`、前端 `teamflow-web/Dockerfile`，与 Compose 构建上下文一致。

## ADR-012 CSRF 只保护 Cookie 接口

- 决策：仅 `POST /api/auth/refresh` 与 `POST /api/auth/logout` 校验 CSRF，令牌经 `GET /api/auth/csrf` 获取。
- 补充：无状态服务禁用 `SessionManagementFilter`，否则每个 Bearer 请求都会清空 `XSRF-TOKEN` Cookie。

## ADR-013 分页与排序实现

- 决策：不引入分页插件，统一 `PageQuery`（page 从 0、size ≤ 100）+ SQL `LIMIT/OFFSET`；排序字段经 `SortWhitelist` 映射为固定列名。
- 影响：ORDER BY 不接受客户端原始输入；列表接口默认追加稳定次级排序列。

## ADR-014 邀请有效期

- 决策：MVP 固定 7 天（`InvitationService.TTL`）。
- 影响：当前不可配置；需要时改为 `app.invitation.ttl` 并补测试。

## ADR-015 项目与任务的操作权限

- 项目：创建/修改/删除需要 OWNER/ADMIN/MANAGER；MEMBER 与 VIEWER 只读。
- 任务：创建/编辑/移动需要 MEMBER 及以上；删除任务需要 MANAGER 及以上；VIEWER 全部只读。
- `ARCHIVED` 项目只读：禁止新建、修改、移动任务；允许 MANAGER 及以上删除任务用于清理；查询与历史不受影响。
- 理由：TECH 6.2 对 MEMBER 的项目操作留了“按策略”，这里统一为“成员可协作任务、管理项目需要更高角色”。

## ADR-016 实时事件与通知投递语义

- Outbox 采用至少一次投递；通知表以 `(user_id, source_event_id)` 唯一约束实现幂等，重复投递不产生重复通知。
- WebSocket 只作为“变化提示”，客户端收到事件后通过 REST 重新拉取看板、评论和通知快照，不作为数据事实源。
- STOMP CONNECT 使用 `Authorization: Bearer <token>` 头验证 JWT，禁止把令牌放入 URL；订阅按工作区成员校验，客户端只能向 `/app/**` 发送。
- 当前使用单实例 Simple Broker；多实例部署时需要外置 Broker Relay 或共享事件总线，属于后续演进。
- WebSocket 会话按用户登记；成员被移除时立即关闭其会话，Token 过期由定时任务关闭（1008），客户端静默续期后重连。
- WebSocket 允许来源默认收敛为本机开发地址（`http://localhost:5173`、`http://127.0.0.1:5173`），生产必须通过 `APP_WEBSOCKET_ALLOWED_ORIGINS` 显式配置。
- 当前投递器使用 Simple Broker，`convertAndSend` 是进程内入队；切换外部 Relay 时应把 STOMP 发送移出数据库事务或拆独立投递进程，避免慢消费者延长事务。

## ADR-017 文档搜索实现

- 采用 PostgreSQL `pg_trgm` + `ILIKE` 部分匹配，按标题相似度排序；查询强制 `workspace_id` 过滤并转义 LIKE 通配符。
- 不把 `simple` 全文配置当作中文分词：当前能力是“部分匹配”，完整中文分词需另行评审 zhparser 或外部搜索服务。
- `V4__document_search_indexes.sql` 创建 title/content 的 GIN trigram 索引；simple FTS 索引经 POC 确认未被查询使用，已在 `V6` 中移除；POC 记录见 docs/SEARCH_POC.md，暂不承诺性能指标。
- 搜索接口对用户维度限流（60 次/分钟），q 长度限制 1–100。

## ADR-018 文档编辑乐观锁

- `documents` 增加 `version BIGINT NOT NULL DEFAULT 0`；更新请求必须携带读取到的 `version`。
- 更新 SQL 使用 `WHERE version = ?`，成功后 `version = version + 1`；0 行时区分 404 与 409 `OPTIMISTIC_LOCK_CONFLICT`。
- 前端在 409 时重新拉取最新文档并提示重新编辑，避免后提交者静默覆盖他人修改。
- 理由：文档是多人协作资源，静默覆盖会造成内容丢失；与任务使用同一套版本号语义，降低理解成本。
