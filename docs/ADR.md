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
- 转让契约固定：请求只带 `userId`；目标必须是本工作区有效成员，非成员按不可见返回 404，转让给自己返回 409 `BUSINESS_CONFLICT`；原 OWNER 固定降为 ADMIN，不提供目标角色参数。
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
- `ARCHIVED` 项目只读：禁止新建、修改、移动任务，禁止发表/删除评论和关联/解除任务-文档；仅允许 MANAGER 及以上删除任务用于清理；查询与历史不受影响。恢复 ACTIVE 后上述写操作恢复。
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

## ADR-019 通知类型生产与评论摘要

- 五种 `NotificationType` 均由真实业务事件生产：任务指派/状态变更、评论、邀请接受、成员角色变更；邀请与成员通知只走个人通知队列，不广播到任务 topic。
- 接收人按业务关系确定并排除操作者：`INVITATION_ACCEPTED` 通知 OWNER 与邀请创建人，`MEMBER_ROLE_CHANGED` 通知被修改角色者。
- 评论通知只保存 `taskId`、`taskTitle`、`commentId` 与安全提示文案，不保存评论正文或 `excerpt`；V9 清理历史通知与未投递 Outbox 中的摘录。
- 理由：枚举与文档已经承诺该通知类型，保持生产者完整；摘要会在删除后继续留存敏感内容，元数据足够支撑通知展示。

## ADR-020 删除幂等与失效资源通知过滤

- 四类软删除资源（任务、项目、评论、文档）以条件 UPDATE 的影响行数作为成功依据；0 行返回 404，避免并发重复删除重复写审计/Outbox。
- 通知生成前复核接收成员与目标资源活跃性：任务/评论删除后，待投递 TASK/COMMENT 事件不生成通知，但事件仍完成投递记录。
- 理由：API 已约定重复删除返回 404；仅校验成员会把历史事件变成指向已删除资源的通知。

## ADR-021 审计 changes 白名单与递归脱敏

- 审计 `changes` 按 action 定义允许字段；未登记 action 丢弃全部字段，避免新接口默认把任意 Map 写入审计。
- 字段值递归处理 Map、Iterable、数组与 POJO，丢弃敏感 key 变体，脱敏 Bearer/JWT/键值凭证形态，限制深度 5、集合 50、字符串 500。
- 理由：审计表可能长期保留，未来调用方增加字段时不能依赖不断补关键词黑名单。

## ADR-022 项目负责人固定为创建者

- MVP 不提供独立的项目负责人指派/变更 API 与 UI；`projects.owner_id` 固定等于 `created_by`，创建项目时两者都由当前用户在服务端写入。
- V10 先回填历史为空/不一致数据，再设置 `owner_id NOT NULL`、`fk_project_owner` 用户外键与 `ck_project_owner_creator` 约束；工作区所有权转让不改变项目 owner。
- 理由：当前产品和审计均未定义项目负责人独立指派流程；固定的领域语义比可空且无外键的“半实现”更可靠。未来需要独立负责人时另行设计迁移、权限、审计与 UI。

## ADR-023 任务-文档关联实时事件与保留策略

- `task_documents` 增加 `(workspace_id, document_id)` 反向查询索引；任务/文档软删除时保留关联行，API 按双方 `deleted_at` 过滤，运维使用 `deploy/scripts/task-document-orphan-report.sql` 监控孤儿数量，MVP 不自动物理清理。
- link/unlink 只有实际插入或删除时才写审计和 `TASK_DOCUMENT_LINKED` / `TASK_DOCUMENT_UNLINKED` Outbox 事件；事件在文档主题广播，前端评论抽屉据此刷新关联列表。
- 理由：保留历史关联并监控可避免不可逆清理；把幂等操作从审计/事件中排除，保证来源事件和推送不重复，同时让多客户端关联列表保持可见更新。

## ADR-024 通知用户维度索引与前端分页

- V11 移除不匹配的 `idx_notification_unread`，新增 `idx_notification_user_time (user_id, created_at DESC, id DESC)` 与相同的 unread 部分索引。
- 前端通知抽屉每页 30 条并支持加载更多；抽屉打开时收到通知推送会重新加载列表，关闭时只刷新未读数；`markRead`/`markAll`/加载失败通过 UI 消息提示。
- 理由：通知查询始终按当前用户过滤，旧 workspace 前缀索引无法支持列表与未读计数；固定 30 条会隐藏第 31 条及之后的通知，实时场景也不能只更新角标。

## ADR-025 密码 UTF-8 字节上限

- 注册与登录密码在 Bean Validation 层限制 UTF-8 不超过 72 字节，防止 BCrypt 编码异常落到 500；注册仍限制 8–64 字符、字母与数字，登录另加 64 字符上限。
- `AuthService` 保留同样的字节边界防线并抛出 `VALIDATION_ERROR`，异常响应不包含 BCrypt/堆栈等内部细节。
- 理由：BCrypt 的 72 字节是字节限制，`@Size` 的字符限制无法覆盖多字节密码；在控制器前拦截并保留服务层防线，避免未来新增入口绕过。

## ADR-026 所有权转让固定降级

- 转让请求只接受目标 `userId`；原 OWNER 固定降为 ADMIN，目标固定升为 OWNER，不提供请求角色参数。
- 目标非本工作区成员按不可见返回 404；转让给自己返回 409；审计与并发转移由同一事务和行锁保证。
- 理由：当前 UI、DTO 与实现都采用单一固定规则；保留“可指定原 OWNER 新角色”的设计会产生未实现的 API 承诺。

## ADR-027 模块边界冻结与 ArchUnit

- 新代码不得直接跨模块访问 Mapper；跨模块查询通过模块暴露的查询接口/门面或评审批准的共享读模型。
- 审计前已有的 20 条跨模块 Mapper 只读依赖由 `ModuleBoundaryTest` 显式清单冻结，只允许减少；Controller 不得直接依赖任何 Mapper。
- 理由：完整重构需要改动多组参数化测试和事务边界，先以可执行门禁阻止债务扩大，并将其作为后续技术债逐步消除。

## ADR-028 Markdown XSS 与安全响应头

- 后端保留原始 Markdown 存储；前端统一通过 `renderMarkdown`（marked + DOMPurify）渲染，禁止直接 `v-html` 原始解析结果；消毒测试覆盖脚本、事件处理器、iframe/form 与 `javascript:` 链接。
- Nginx 增加 CSP、`X-Content-Type-Options`、`X-Frame-Options`；CSP 只允许同源脚本，样式允许内联属性以兼容组件库；连接来源允许同源与 `ws:`/`wss:` scheme，图片来源允许同源、`data:`、`blob:` 和任意 HTTPS，后两项是保留 WebSocket/Markdown 远程图片能力的显式放宽项。
- 理由：当前唯一富文本渲染点虽已清洗，但缺少回归测试和安全头纵深；统一入口与配置测试让新增渲染点无法默默绕过边界。

## ADR-029 跨模块 Mapper 依赖清零

- 2026-12-15 将 ADR-027 中冻结的 20 条跨模块 Mapper 依赖全部迁移为 7 个模块 API 接口：`UserModuleApi`、`ProjectModuleApi`、`TaskModuleApi`、`MemberModuleApi`、`AuthSessionModuleApi`、`CommentModuleApi`、`DocumentModuleApi`。
- 每个模块在 `<module>.api` 包暴露 Java 接口，实现类只委托本模块 Mapper；调用方只依赖接口，不依赖实现类，也不再导入其他模块 Mapper。
- 原冻结依赖包含必要写入（用户创建、邀请接受/成员维护、成员移除后的任务负责人清理、会话撤销），因此模块 API 在只读查询之外保留最小必要写方法；不借此扩展为通用 CRUD 门面。
- `ModuleBoundaryTest` 移除历史例外清单，任何跨模块 Mapper 依赖都会使构建失败；Controller 仍不得依赖 Mapper。当前跨模块 Mapper 依赖为 0。
- `MyBatisConfig` 的 `@MapperScan` 限定为只扫描标注 `@Mapper` 的接口，避免模块 API 接口被 MyBatis 误注册为重复 Mapper Bean；`MyBatisConfigTest` 锁定该限制。
- 理由：以编译期接口替代跨模块 Mapper 与表访问，模块可以独立演进查询实现；ArchUnit 由冻结债务改为禁止新增。
