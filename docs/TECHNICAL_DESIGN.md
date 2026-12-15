# TeamFlow 技术设计文档（TECHNICAL_DESIGN）

> 文档版本：v1.0  
> 状态：开发基线  
> 更新日期：2026-12-15
> 项目：TeamFlow——多租户团队协作与任务管理平台  
> 配套文档：[API.md](./API.md)、[DEPLOYMENT.md](./DEPLOYMENT.md)、[TESTING.md](./TESTING.md)

## 1. 文档定位与设计原则

本文件定义 TeamFlow 的技术架构、模块边界、领域模型、数据库约束、安全策略及关键技术实现。项目总体开发方案是本文件的上位总纲；当本文件与总体方案冲突时，应先记录差异并更新文档，不得由开发人员或 AI Agent 自行选择其中一套实现。

### 1.1 项目目标

TeamFlow 面向中小型团队及企业组织，提供工作区管理、项目管理、任务看板、实时协作、团队文档、通知与操作审计能力。项目采用前后端分离和模块化单体架构，重点验证以下工程能力：

- Java 与 Spring Boot 企业级后端开发。
- 工作区级多租户隔离与资源级 RBAC。
- PostgreSQL 关系约束、事务、索引与查询优化。
- Redis 缓存、限流及短期状态管理。
- WebSocket/STOMP 实时协作。
- 乐观锁、任务状态机及 Transactional Outbox。
- 自动化测试、容器化部署与 CI/CD。

### 1.2 架构原则

1. **模块化单体优先**：MVP 不拆分微服务，业务模块在同一个 Spring Boot 应用中运行。
2. **数据库是业务事实源**：任务、项目、通知、审计等持久化数据以 PostgreSQL 为准；WebSocket 只用于事件通知。
3. **租户边界不可绕过**：业务资源必须关联 `workspace_id`，服务层校验与数据库约束双重保护。
4. **权限在后端执行**：前端路由和按钮控制只改善体验，不能代替后端鉴权。
5. **事务边界清晰**：写业务数据、历史记录及 Outbox 事件时明确事务范围。
6. **可测试性优先**：权限、状态机、租户隔离、并发与事件可靠性必须具备自动化测试。
7. **有证据才写性能指标**：性能数据、覆盖率、吞吐量均以可复现测试结果为准。

## 2. 技术栈与版本基线

| 层级 | 选型 | 版本基线 |
|---|---|---|
| 语言 | Java 21 LTS | 编译目标固定 21 |
| 后端框架 | Spring Boot | 4.1.3 |
| Spring Framework | Spring Framework | 7.0.11（BOM 管理） |
| 安全 | Spring Security | 7.1.3（BOM 管理） |
| 认证令牌 | Spring Security OAuth2 Resource Server（JWT / HS256） | 由 BOM 管理 |
| 持久层 | mybatis-spring-boot-starter | 4.1.0（显式；MyBatis Core 3.5.19、mybatis-spring 4.1.0） |
| 数据库 | PostgreSQL | 17；JDBC 驱动 42.7.14（BOM 管理） |
| 缓存 | Redis | 7 |
| 实时通信 | Spring WebSocket + STOMP | 随 Spring Framework |
| 数据库迁移 | Flyway | 12.4.0（BOM 管理） |
| JSON 序列化 | Jackson 3 | 3.1.8（BOM 管理） |
| API 文档 | springdoc-openapi-starter-webmvc-ui | 3.3.0（显式） |
| 后端测试 | JUnit 5、Mockito、MockMvc、Testcontainers | Testcontainers 2.0.5（BOM 管理，2.x 模块坐标） |
| 前端 | Vue 3、TypeScript、Vite | 以 lockfile 锁定 |
| UI | Element Plus | 以 lockfile 锁定 |
| 状态管理 | Pinia | 以 lockfile 锁定 |
| 前端配套 | Vue Router、Axios | 以 lockfile 锁定 |
| 前端测试 | Vitest、Playwright | 以 lockfile 锁定 |
| 开发工具 | ESLint | 以 lockfile 锁定 |
| 性能测试 | k6 | 固定版本 |
| 部署 | Docker Compose、Nginx | 镜像锁定版本或 digest |
| CI/CD | GitHub Actions | 自动检查、测试和构建 |

### 2.1 版本锁定规则

- Java 编译目标固定为 21。
- Spring Framework、Spring Security、Jackson、Flyway、Micrometer、PostgreSQL JDBC 由 Spring Boot BOM 统一管理，不手工覆盖其版本；Spring Security 以 BOM 给出的 7.1.x 为准，不降级到 7.0.x。
- mybatis-spring-boot-starter 固定 4.1.0；MyBatis Core 3.5.19 与 mybatis-spring 4.1.0 由其传递依赖决定，不要在 POM 中另声明不同版本。
- springdoc-openapi-starter-webmvc-ui 固定 3.3.0，必须在初始化阶段验证与 Spring Boot 4.1.3 的兼容性。
- Testcontainers 使用 BOM 管理的 2.0.5，依赖坐标必须使用 2.x 命名（如 `testcontainers-postgresql`），不得沿用 1.x 的 `postgresql` 坐标。
- Maven 使用明确版本；Node.js 使用项目锁定版本，前端依赖提交 lockfile。
- 不使用 `latest` 等浮动依赖版本；容器镜像应在部署配置中锁定经过验证的版本或 digest。

### 2.2 Boot 4 依赖基线与兼容性要求

Spring Boot 4.1.3 的 BOM（`spring-boot-dependencies-4.1.3.pom`）管理以下关键版本：

| 依赖 | BOM 管理版本 | 处理方式 |
|---|---|---|
| Spring Framework | 7.0.11 | 不显式指定 |
| Spring Security | 7.1.3 | 不显式指定，不降级到 7.0.x |
| Jackson 3 | 3.1.8 | 不显式指定 |
| Flyway | 12.4.0 | 不显式指定 |
| PostgreSQL JDBC | 42.7.14 | 不显式指定 |
| Micrometer | 1.17.3 | 不显式指定 |
| Testcontainers | 2.0.5 | 不显式指定，使用 2.x 模块坐标 |
| springdoc-openapi | 不在 BOM 中 | 固定 3.3.0 |
| mybatis-spring-boot-starter | 不在 BOM 中 | 固定 4.1.0 |

Jackson 3 迁移要点：

- Spring Boot 4 默认使用 Jackson 3，包名由 `com.fasterxml.jackson.*` 迁移到 `tools.jackson.*`，`ObjectMapper` 等 API 与 Jackson 2 不兼容。
- `jackson-annotations` 仍沿用 `com.fasterxml.jackson.annotation` 包名，注解写法基本不变；不能据此认为 Boot 4 仍完整支持 Jackson 2。
- 自定义序列化器、全局 `ObjectMapper` 配置和 JSON 工具类必须按 Jackson 3 API 编写；不得在同一应用中混用 Jackson 2 与 Jackson 3 组件。
- 若第三方库强依赖 Jackson 2，必须单独记录 ADR，并在初始化阶段验证类路径冲突与序列化行为。

Testcontainers 2.x 要点：

- 模块坐标由 `org.testcontainers:postgresql` 改为 `org.testcontainers:testcontainers-postgresql`，旧坐标最高只发布到 1.21.4。
- JUnit 5 集成使用 `org.testcontainers:testcontainers-junit-jupiter`。
- Testcontainers 官方不提供 Redis 模块，Redis 容器测试使用 `GenericContainer("redis:7")`。

## 3. 总体架构

```text
Browser
  │ HTTPS / REST / WebSocket(STOMP)
  ▼
Nginx
  ├── /       → Vue 3 静态资源
  ├── /api/** → Spring Boot API
  └── /ws/**  → Spring WebSocket
                   │
                   ▼
             Spring Boot 4.1
              ├── auth / user
              ├── workspace / member / invitation
              ├── project / task / comment
              ├── document / search
              ├── notification / realtime
              ├── audit / outbox
              └── common / cache / monitoring
                   │
            ┌──────┴──────┐
            ▼             ▼
       PostgreSQL       Redis
```

### 3.1 架构形态

- 单个 Spring Boot 应用承载核心业务模块。
- 模块之间通过服务接口或明确的应用层事件协作。
- Controller 不得直接跨模块调用 Mapper。
- 跨模块 Mapper 依赖已清零：原 20 条存量依赖已迁移为所属模块的 API 接口，`ModuleBoundaryTest` 不再保留例外清单，任何跨模块 Mapper 访问都会使构建失败；Controller 不得访问任何 Mapper。
- 不在 MVP 引入 Spring Cloud、服务注册中心、RabbitMQ、Kubernetes 或独立搜索集群。
- 后续如需多实例部署，必须先补充 WebSocket Broker、在线状态和事件分发方案，再扩展实例数。

### 3.1.1 跨模块模块 API

每个业务模块在 `<module>.api` 包暴露 Java 接口，实现类只委托本模块 Mapper；跨模块调用方只依赖接口。

| 模块 | API 接口 | 当前跨模块调用方 |
|---|---|---|
| user | `UserModuleApi` | AuthService、InvitationService |
| project | `ProjectModuleApi` | CommentService、DocumentService、TaskService |
| task | `TaskModuleApi` | CommentService、DocumentService、MemberService、NotificationService |
| member | `MemberModuleApi` | InvitationService、NotificationService、StompAuthInterceptor、TaskService、WorkspaceAccess、WorkspaceService |
| auth | `AuthSessionModuleApi` | JwtSessionValidator、RealtimeSessionJanitor、UserService |
| comment | `CommentModuleApi` | NotificationService |
| document | `DocumentModuleApi` | SearchService |

原冻结依赖包含必要写入，因此 `UserModuleApi`、`MemberModuleApi`、`TaskModuleApi`、`AuthSessionModuleApi` 在查询之外保留最小必要写方法（用户创建、成员插入/角色更新、成员移除后的负责人清理、会话锁与撤销）；不得扩展为其他模块的通用 CRUD 入口。

MyBatis 仅扫描显式标注 `@Mapper` 的接口（`MyBatisConfig`），不得把模块 API 接口误注册为 MyBatis Mapper。

### 3.2 后端分层

| 层级 | 职责 |
|---|---|
| Controller | HTTP/STOMP 入口、DTO 校验、响应封装 |
| Application/Service | 用例编排、事务边界、权限检查 |
| Domain | 状态机、业务规则、领域对象与枚举 |
| Mapper | MyBatis SQL 与数据持久化 |
| DTO | API 请求和响应模型 |
| Entity | 数据库映射对象，不直接暴露给 API |
| Config | Security、Redis、WebSocket、OpenAPI 等基础配置 |

### 3.3 推荐工程结构

```text
teamflow-server/
├── src/main/java/com/teamflow/
│   ├── TeamFlowApplication.java
│   ├── common/              # 统一响应、异常、分页、校验
│   ├── auth/                # 登录、JWT、刷新会话
│   ├── user/                # 用户资料
│   ├── workspace/           # 工作区与租户边界
│   ├── member/              # 工作区成员与角色
│   ├── invitation/          # 邀请生命周期
│   ├── project/             # 项目管理
│   ├── task/                # 任务、看板、状态机
│   ├── comment/             # 任务评论
│   ├── document/            # Markdown 文档
│   ├── search/              # 文档检索
│   ├── notification/        # 持久化通知
│   ├── realtime/            # WebSocket/STOMP
│   ├── audit/               # 操作审计
│   ├── outbox/              # 可靠事件投递
│   ├── cache/               # 缓存与限流
│   ├── monitoring/          # 应用监控
│   └── config/              # 全局配置
├── src/main/resources/
│   ├── mapper/
│   ├── db/migration/
│   ├── application.yml
│   ├── application-dev.yml
│   └── application-prod.yml
└── src/test/java/com/teamflow/
```

每个业务包内部按需采用 `controller/`、`service/`、`mapper/`、`domain/`、`dto/`、`entity/`、`enums/`、`event/`。不为每个简单类机械创建空目录。

## 4. 业务模块与边界

| 模块 | 主要职责 | 关键约束 |
|---|---|---|
| auth | 注册、登录、刷新、登出 | 密码哈希；刷新令牌轮换 |
| user | 用户资料、账号状态 | 用户全局身份，不依附单一工作区 |
| workspace | 工作区创建、修改、删除 | 工作区是租户边界 |
| member | 成员、角色、成员移除 | `(workspace_id,user_id)` 唯一 |
| invitation | 邀请、接受、撤销、过期 | Token 只保存哈希且一次性使用 |
| project | 项目 CRUD、负责人 | 项目必须归属一个工作区 |
| task | 任务 CRUD、看板、状态变更 | 状态机、排序、乐观锁 |
| comment | 任务评论 | 评论与任务同属一个工作区 |
| document | Markdown 文档管理 | 文档必须归属一个工作区 |
| search | 文档检索 | 必须按工作区过滤 |
| notification | 通知列表、已读状态 | 通知持久化，按接收用户授权 |
| realtime | STOMP 连接、订阅、推送 | CONNECT/SUBSCRIBE/SEND 分别授权 |
| audit | 关键操作审计 | 记录操作者、资源、动作和时间 |
| outbox | 事务事件投递 | 至少一次投递，消费端幂等 |

## 5. 领域模型与数据库设计

### 5.1 核心表

| 表名 | 作用 | 核心字段 |
|---|---|---|
| users | 用户 | id、email、password_hash、display_name、status |
| workspaces | 工作区/租户 | id、name、owner_id、deleted_at |
| workspace_members | 成员及角色 | workspace_id、user_id、role、joined_at、deleted_at |
| workspace_invitations | 成员邀请 | workspace_id、email、role、token_hash、expires_at、accepted_at、revoked_at |
| refresh_sessions | 登录会话 | user_id、token_hash、token_family、expires_at、revoked_at、last_used_at |
| projects | 项目 | id、workspace_id、name、status、owner_id、created_by、deleted_at |
| tasks | 任务 | id、workspace_id、project_id、title、status、priority、assignee_id、due_date、position、version、deleted_at |
| task_history | 任务历史 | workspace_id、task_id、operator_id、old_status、new_status、remark、created_at |
| comments | 评论 | workspace_id、task_id、author_id、content、created_at、deleted_at |
| documents | 文档 | id、workspace_id、title、content_md、created_by、updated_by、deleted_at |
| task_documents | 任务文档关联 | workspace_id、task_id、document_id、created_at |
| notifications | 通知 | id、workspace_id、user_id、source_event_id、type、payload_json、read_at、created_at |
| audit_logs | 审计日志 | workspace_id、actor_id、action、resource_type、resource_id、changes_json、trace_id |
| outbox_events | 事件投递 | event_id、workspace_id、event_type、aggregate_id、payload、status、retry_count、next_attempt_at、published_at |

带 `deleted_at` 的表采用软删除，删除与级联规则见 5.7。

### 5.2 多租户数据库完整性

所有工作区业务资源都必须具有 `workspace_id`。应用层所有查询必须显式传入当前工作区并校验成员权限。数据库通过复合唯一约束和复合外键阻止跨工作区错误关联。

推荐约束示例：

```sql
-- 成员表是复合外键目标，必须保留非部分唯一约束；
-- 移除成员后重新邀请时复用原行并清除 deleted_at，见 5.7
ALTER TABLE workspace_members
  ADD CONSTRAINT uk_workspace_member UNIQUE (workspace_id, user_id);

-- 部分唯一索引只用于非外键目标，例如同一工作区同一邮箱只能有一个待处理邀请
CREATE UNIQUE INDEX uk_invitation_pending
  ON workspace_invitations (workspace_id, email)
  WHERE accepted_at IS NULL AND revoked_at IS NULL;

ALTER TABLE projects
  ADD CONSTRAINT uk_project_workspace_id UNIQUE (workspace_id, id);

ALTER TABLE tasks
  ADD CONSTRAINT uk_task_workspace_id UNIQUE (workspace_id, id);

ALTER TABLE tasks
  ADD CONSTRAINT fk_task_project_workspace
  FOREIGN KEY (workspace_id, project_id)
  REFERENCES projects (workspace_id, id);

ALTER TABLE tasks
  ADD CONSTRAINT fk_task_assignee_workspace_member
  FOREIGN KEY (workspace_id, assignee_id)
  REFERENCES workspace_members (workspace_id, user_id);

ALTER TABLE comments
  ADD CONSTRAINT fk_comment_task_workspace
  FOREIGN KEY (workspace_id, task_id)
  REFERENCES tasks (workspace_id, id);
```

`assignee_id` 允许为空时，复合外键按 PostgreSQL 默认的 MATCH SIMPLE 规则处理；仍需在业务层校验分配规则。任务、文档等表需要建立 `(workspace_id,id)` 唯一约束，关联表使用相应复合外键。

通知幂等必须由数据库兜底，不能只在应用层判断。`notifications` 记录来源事件并建立唯一约束：

```sql
ALTER TABLE notifications
  ADD CONSTRAINT uk_notification_user_event UNIQUE (user_id, source_event_id);
```

约定一条 Outbox 事件对同一接收用户最多生成一条通知。若后续需要"同一条事件产生多种通知类型"，改用独立的 `processed_event_consumers(consumer, event_id)` 去重表，并在本文档登记该变更；两种方案都必须选定其一，不得只写"消费端幂等"。

### 5.3 任务排序与并发字段

- `position BIGINT NOT NULL`：同一项目、同一状态列内的排序值。
- `version BIGINT NOT NULL DEFAULT 0`：乐观锁版本。
- 看板读取按 `position ASC, id ASC` 排序。
- 列表自定义排序经白名单映射：默认 `position ASC, id ASC`；`priority`/`status` 使用业务 rank 的 CASE 排序；自定义排序统一追加 `id ASC` 保证分页稳定。
- 移动任务时在一个事务中校验工作区、项目、当前状态、目标状态和版本，再更新状态与位置。
- 初始采用间隔整数排序，例如 1024、2048、3072；间隔不足时重排该列任务。

乐观锁更新示例：

```sql
UPDATE tasks
SET status = :status,
    position = :position,
    version = version + 1,
    updated_at = NOW()
WHERE id = :task_id
  AND workspace_id = :workspace_id
  AND version = :expected_version;
```

更新行数为 0 时，不得静默覆盖；应区分资源不可见、资源不存在和版本冲突，并按 API 规范返回错误。

#### 5.3.1 看板列并发排序

同一看板列（`workspace_id + project_id + status`）内的移动必须串行化。MVP 使用 PostgreSQL 事务级 advisory lock：

1. 在同一事务内先获取锁，再做任何读写。跨列移动需要源列与目标列两把锁，按 `TaskStatus` 枚举顺序获取，避免死锁。示例：

   ```sql
   SELECT pg_advisory_xact_lock(
     hashtextextended('board:' || :workspace_id || ':' || :project_id || ':' || :status, 0)
   );
   ```

2. 设置 `SET LOCAL lock_timeout = '2s'`，等待超时返回 409 `BUSINESS_CONFLICT`，避免请求长期阻塞。
3. 持锁后读取当前列任务，校验版本、状态机、资源归属，再写入 `position`、自增 `version`，并插入历史、审计与 Outbox。
4. 事务提交或回滚时锁自动释放，不需要显式解锁。
5. `position` 不要求唯一。读取与展示统一按 `position ASC, id ASC` 排序，即使出现相同 position 也有确定顺序；间隔不足时在同一把锁内重排该列，避免中间状态被并发读到。

不使用 `SELECT ... FOR UPDATE` 锁定整列任务行，因为列越长锁范围越大；也不使用进程内锁，它只对单实例单 JVM 有效。

### 5.4 推荐索引

```sql
CREATE INDEX idx_project_workspace_status
  ON projects (workspace_id, status);

CREATE INDEX idx_task_board
  ON tasks (workspace_id, project_id, status, position, id);

CREATE INDEX idx_task_assignee_due
  ON tasks (workspace_id, assignee_id, due_date);

CREATE INDEX idx_task_documents_workspace_document
  ON task_documents (workspace_id, document_id);

CREATE INDEX idx_notification_user_time
  ON notifications (user_id, created_at DESC, id DESC);

CREATE INDEX idx_notification_user_unread
  ON notifications (user_id, created_at DESC, id DESC)
  WHERE read_at IS NULL;

CREATE INDEX idx_audit_workspace_time
  ON audit_logs (workspace_id, created_at DESC);
```

索引以真实查询和 `EXPLAIN (ANALYZE, BUFFERS)` 验证结果为准，避免无依据地增加索引。

### 5.5 Flyway 规范

- 迁移命名：`V{版本号}__{描述}.sql`。
- 已执行迁移文件禁止修改；调整通过新版本迁移完成。
- Schema 变更只能通过 Flyway 管理，禁止手工修改生产库结构。
- 空数据库初始化和已有版本升级都必须纳入测试。

### 5.6 领域枚举与状态取值

枚举值必须在 Java Enum、数据库字段、DTO 校验和前端选项四处保持一致；数据库以字符串存储，不使用数值魔法值。

```java
public enum UserStatus { ACTIVE, DISABLED }

public enum ProjectStatus { ACTIVE, ARCHIVED }

public enum TaskStatus { TODO, IN_PROGRESS, BLOCKED, DONE, CANCELLED }

public enum TaskPriority { LOW, MEDIUM, HIGH, URGENT }

public enum WorkspaceRole { OWNER, ADMIN, MANAGER, MEMBER, VIEWER }

public enum InvitationStatus { PENDING, ACCEPTED, REVOKED, EXPIRED }

public enum NotificationType {
    TASK_ASSIGNED, TASK_STATUS_CHANGED, COMMENT_ADDED, INVITATION_ACCEPTED, MEMBER_ROLE_CHANGED
}

public enum OutboxEventStatus { PENDING, PUBLISHED, DEAD }
```

约束：

- `ProjectStatus` 新建项目默认 `ACTIVE`；`ARCHIVED` 项目只读，不允许新增任务或移动任务。
- `TaskPriority` 未指定时默认 `MEDIUM`。
- `InvitationStatus` 的 `EXPIRED` 由 `expires_at` 与当前时间判定；若表中不保存派生状态，查询必须显式按 `expires_at` 过滤，避免接受过期邀请。
- `workspace_members.role` 只允许 `WorkspaceRole` 取值，且必须与 `workspaces.owner_id` 保持一致，规则见 6.2.1。
- 数据库可为枚举字段增加 `CHECK` 约束兜底；新增枚举值必须同步更新迁移脚本、DTO 校验、前端选项和测试。

### 5.7 删除与保留策略

MVP 统一采用软删除：业务资源删除只设置 `deleted_at`，不物理删除数据。原因有三：保留任务历史与审计的关联对象；避免 `tasks.assignee_id` 等复合外键因成员被移除而失效；为后续修复留出数据。

| 资源 | 删除行为 | 说明 |
|---|---|---|
| users | 不删除（MVP 不提供账号注销） | 禁用通过 `status = DISABLED` 表达 |
| workspaces | 软删除，并级联软删其下 projects、tasks、comments、documents | 仅 OWNER 可执行 |
| workspace_members | 软删除（移除成员） | 保留行以维持任务历史与 assignee 外键；重新邀请时复用原行并清除 `deleted_at` |
| projects | 软删除，并级联软删其下 tasks | 任务历史保留 |
| tasks | 软删除；comments、task_history、task_documents 行保留 | 关联查询按任务可见性过滤 |
| comments | 软删除（作者本人或 ADMIN 及以上） | 保留审计线索 |
| documents | 软删除；task_documents 行保留 | 文档内容保留供审计 |
| task_documents | 解除关联时物理删除；任务/文档软删除时保留并自动过滤 | V11 反向查询索引；孤儿关联由运维报表监控，MVP 不自动清理 |
| task_history、audit_logs、outbox_events | 不删除 | 审计与事件投递依据 |

规则：

1. 所有业务查询默认附加 `deleted_at IS NULL`；只有审计（按删除后的显式授权规则）、后台修复/运维查询可显式读取已删除数据。`task_history` 行保留在数据库中供追溯，但任务历史 API 对已删除任务、项目或工作区返回 404。
2. 唯一性按资源性质处理：复合外键目标（如 `workspace_members`）必须保留非部分唯一约束，成员被移除后重新邀请时复用原行并清除 `deleted_at`；非外键目标可使用部分唯一索引，例如待处理邀请见 5.2 的 `uk_invitation_pending`。
3. 复合外键仍引用原行，已软删的成员、项目、任务不会破坏历史数据；但业务层加载资源时必须校验 `deleted_at IS NULL`，否则返回 404。
4. 删除、级联删除、审计记录与 Outbox 事件必须在同一事务内完成。
5. 删除授权后以条件 UPDATE 的影响行数判定成功，0 行返回 404；并发重复删除只有一个请求成功，只产生一条审计与一条事件。
6. 删除任务或评论后，待投递的 Outbox 事件在生成通知前复核任务/评论仍活跃，不生成指向已删资源的通知；事件本身仍正常完成投递记录。
7. 幂等：对已删除资源再次执行删除返回 404，不视为成功。
8. MVP 不提供恢复接口，`deleted_at` 仅保留供运维修复；恢复能力后续单独立项。
9. 任务/文档软删除不物理清理 `task_documents`，读取按双方 `deleted_at` 过滤；反向查询走 V11 索引，容量由 `deploy/scripts/task-document-orphan-report.sql` 监控。

## 6. 认证与授权设计

### 6.1 JWT 会话

- Access Token：建议默认有效期 15 分钟，保存在前端内存。
- Refresh Token：建议默认有效期 7 天，通过 HttpOnly、Secure Cookie 传递。
- 密码使用 BCrypt 等安全密码编码器保存，禁止明文存储或写入日志。注册/登录密码 UTF-8 字节数不得超过 72（BCrypt 上限）；注册同时限制 8–64 字符并通过 Bean Validation 在控制器前返回 400，服务层保留同样的边界防线，避免编码器异常落到 500。
- Refresh Token 每次使用后轮换，旧令牌失效。
- 使用令牌族标识检测旧 Refresh Token 重放；发生重放时按策略撤销对应令牌族。
- `refresh_sessions` 持久化会话及令牌哈希，支持设备列表、单设备撤销和登出。
- Cookie 写接口必须配置适当 SameSite 与 CSRF 防护策略。
- Access Token 为 HS256 签名的 JWT，载荷包含 `sub`（用户 ID）、`sid`（令牌族标识）、`iss`、`iat`、`exp` 与展示用字段；资源服务器每次校验令牌族仍有活跃会话且用户为 ACTIVE。密钥由 `JWT_SECRET` 注入且不少于 32 字节。
- CSRF 只保护依赖 Cookie 的 `POST /api/auth/refresh` 与 `POST /api/auth/logout`；Bearer Token 请求不会被浏览器自动携带，不参与 CSRF。
- 客户端通过 `GET /api/auth/csrf` 获取 CSRF Token（同时写入非 HttpOnly 的 `XSRF-TOKEN` Cookie），写请求需回传 `X-XSRF-TOKEN` 头。

### 6.2 固定角色模型

MVP 使用固定工作区角色，不实现动态角色编辑器。

| 操作 | OWNER | ADMIN | MANAGER | MEMBER | VIEWER |
|---|---:|---:|---:|---:|---:|
| 删除/转让工作区 | 是 | 否 | 否 | 否 | 否 |
| 管理成员与角色 | 是 | 是 | 否 | 否 | 否 |
| 创建/管理项目 | 是 | 是 | 是 | 按策略 | 否 |
| 创建/编辑任务 | 是 | 是 | 是 | 是 | 否 |
| 评论 | 是 | 是 | 是 | 是 | 否 |
| 查看/编辑文档 | 是 | 是 | 是 | 是 | 只读 |
| 查看审计日志 | 是 | 是 | 否 | 否 | 否 |

具体到项目范围的权限还需校验资源归属与业务规则。MANAGER 的管理范围在 MVP 统一定义为当前工作区内的项目，不在不同接口中做不一致解释。

`ARCHIVED` 项目只读：禁止创建/修改/移动任务、发表/删除评论、关联/解除任务-文档；仅允许 MANAGER 及以上删除任务用于清理。恢复 `ACTIVE` 后写操作恢复。该规则由服务端强制，前端只负责隐藏写入口。

项目 `owner_id` 固定等于 `created_by`：由创建项目的当前用户在服务端同时写入，MVP 无项目负责人变更 API/UI，工作区所有权转让不改变项目所属关系。数据库以 `owner_id NOT NULL`、`fk_project_owner` 与 `ck_project_owner_creator` 约束固化；如未来需要独立指派项目负责人，必须新增迁移、权限规则、审计和 UI，而不是复用当前字段。

#### 6.2.1 角色授予与所有权转让

MVP 基线决策：

1. 每个工作区有且只有一个 OWNER，`workspaces.owner_id` 必须与 `workspace_members.role = 'OWNER'` 指向同一用户。
2. OWNER 不能被移除或降级；OWNER 不能移除自己，必须先完成所有权转让。
3. 只有 OWNER 可以执行 `POST /api/workspaces/{workspaceId}/transfer-ownership`。转让统一先锁定工作区行，再在单个事务内：将原 OWNER 降为 `ADMIN`、将目标成员升为 `OWNER`、条件更新 `workspaces.owner_id`；成员变更使用期望角色条件更新，0 行返回 409。提交后失效双方权限缓存。
4. ADMIN 可以授予或撤销 ADMIN、MANAGER、MEMBER、VIEWER，但不能授予 OWNER，也不能修改 OWNER 的角色。
5. ADMIN 不能降级或移除其他 ADMIN；该操作只能由 OWNER 执行，避免管理员互相降级。
6. 移除最后一个 OWNER、降级 OWNER 返回 409 `BUSINESS_CONFLICT`；把所有权转让给非本工作区成员按不可见资源返回 404 `RESOURCE_NOT_FOUND`，转让给自己返回 409。MVP 的转让请求只包含目标用户 `userId`，原 OWNER 固定降为 `ADMIN`，不支持请求指定其新角色。
7. 成员角色变更与成员移除统一经 `WorkspaceAccess` 校验，并先锁定工作区行、再读取数据库最新成员行（不使用角色缓存作为授权事实）；提交后仍清理角色缓存。

### 6.3 权限执行

推荐使用 `@EnableMethodSecurity` 和统一 `PermissionManager`。权限判断至少包含：

1. 从已认证主体获取 `userId`，不能信任客户端传来的操作者 ID。
2. 验证用户是否为当前工作区成员。
3. 获取成员角色并检查动作权限。
4. 验证项目、任务、文档等资源确实属于该工作区。
5. 验证目标成员、任务状态等业务约束。

示例：

```java
@PreAuthorize("@permissionManager.canUpdateTask(authentication, #workspaceId, #taskId)")
public TaskDto updateTask(Long workspaceId, Long taskId, UpdateTaskRequest request) {
    // 由 Service 执行业务规则、事务与乐观锁
}
```

角色缓存组件不参与授权判定：所有成员关系与角色检查直接读取数据库，避免撤销或降级后的缓存窗口。数据库复合外键是数据完整性防线，不代替应用层授权。成员角色变更、成员移除、工作区所有权转让后仍会清理缓存作为运维卫生。

对外错误语义统一遵循 [API.md](./API.md)：未认证返回 401；已认证但角色权限不足且资源可见返回 403；资源不存在或跨工作区访问不可见返回 404。不得为隐藏租户信息把所有授权失败统一成 404。

### 6.4 Markdown 富文本与浏览器安全

- 后端按原样存储 Markdown，不执行或过滤 HTML；所有展示点必须在渲染时通过 `src/utils/markdown.ts` 的 `renderMarkdown`（marked + DOMPurify）消毒，禁止直接把 `marked.parse` 结果交给 `v-html`。新增渲染点或导出能力必须复用同一消毒边界并补恶意输入测试。
- 消毒配置移除 `script`、`style`、`iframe`、`form` 及表单控件等标签与 `style` 属性；链接协议由 DOMPurify 的 URI 策略限制，`javascript:` 等不会保留为可点击链接。
- Nginx 统一发送 CSP、`X-Content-Type-Options: nosniff`、`X-Frame-Options: DENY` 和 `Referrer-Policy`。CSP 只允许同源脚本；样式允许内联属性以满足组件库运行；图片来源允许同源、`data:`、`blob:` 和任意 HTTPS（保留 Markdown 远程图片）；连接来源允许同源以及 `ws:`/`wss:` scheme（WebSocket 兼容性）。图片与连接的范围是当前显式放宽项，新增外部来源或收紧策略必须经过评审并同步 CSP、配置测试与本文档。

## 7. 任务状态机与事务规则

### 7.1 状态

- `TODO`
- `IN_PROGRESS`
- `BLOCKED`
- `DONE`
- `CANCELLED`

MVP 允许的转换：

| 当前状态 | 允许目标状态 |
|---|---|
| TODO | IN_PROGRESS、CANCELLED |
| IN_PROGRESS | TODO、BLOCKED、DONE |
| BLOCKED | IN_PROGRESS、CANCELLED |
| DONE | IN_PROGRESS（重新打开） |
| CANCELLED | TODO（恢复） |

状态转换必须集中在 Domain/Service 规则中，不允许 Controller 或 Mapper 直接任意写入状态。

### 7.2 事务边界

任务关键写操作建议在同一个数据库事务中完成：

1. 加载并校验工作区和任务资源。
2. 检查权限及状态转换。
3. 通过版本条件更新任务。
4. 插入 `task_history`。
5. 插入 `audit_logs`（如该操作属于审计范围）。
6. 插入 `outbox_events`。
7. 提交事务。

事务提交之后由后台投递器推送事件。不能在数据库事务提交之前向其他用户广播成功事件。

## 8. Outbox 与通知

### 8.1 设计

MVP 使用 PostgreSQL Transactional Outbox，不引入 RabbitMQ。

事件投递器定期扫描待投递事件，使用短事务和 `FOR UPDATE SKIP LOCKED` 领取事件，完成投递后更新状态。失败事件记录重试次数和下次执行时间，采用退避重试；超过上限进入 `DEAD` 状态并可查询排查。

### 8.2 可靠性语义

- Outbox 提供至少一次投递，不承诺天然 exactly-once。
- 每个事件有唯一 `event_id`。
- 消费端或通知创建逻辑根据事件 ID 做幂等去重。
- WebSocket 失败不回滚已经成功的业务事务。
- 持久化通知和审计数据以数据库为准，前端重新连接后通过 REST 拉取快照。
- 任务-文档关联仅在真正插入/删除时写 `TASK_DOCUMENT_LINKED` / `TASK_DOCUMENT_UNLINKED` 事件并广播到文档主题；重复 link/unlink 幂等，不重复写审计或事件。

### 8.3 通知类型与接收人

- `TASK_ASSIGNED`：任务创建/更新后通知被指派人；`TASK_STATUS_CHANGED`：通知任务负责人与创建者（不通知操作者）。
- `COMMENT_ADDED`：通知任务负责人与创建者（不通知评论作者）；payload 只保留 `taskId`、`taskTitle`、`commentId` 与安全提示文案，不持久化评论正文或 `excerpt`。
- `INVITATION_ACCEPTED`：通知工作区 OWNER 与邀请创建人（去重，不通知接受邀请的操作者）。
- `MEMBER_ROLE_CHANGED`：通知被调整角色的成员本人（不通知执行变更的 ADMIN）。
- 通知生成前复核接收者仍是活跃成员，并对任务/评论类通知复核目标资源仍活跃；删除后的待投递事件不产生新通知。V9 清理历史 `COMMENT_ADDED` 通知与待投递 Outbox 中的评论摘录。
- 前端通知列表按 `user_id` 维度分页，每次加载 30 条并支持继续加载；抽屉打开时收到新通知事件会重新加载列表，抽屉关闭时只刷新未读数。通知查询使用 V11 的用户时间索引与用户未读部分索引。

## 9. WebSocket/STOMP 设计

### 9.1 目的地约定

客户端订阅：

- `/topic/workspaces/{workspaceId}/tasks`
- `/topic/workspaces/{workspaceId}/comments`
- `/user/queue/notifications`
- `/user/queue/workspace-events`

客户端发送：

- 当前不提供 `/app/workspaces/{workspaceId}/presence`；在线状态/Presence 不属于 MVP，若未来实现必须先补充受控消息、权限与共享状态设计。

客户端不得直接向 `/topic/**` 或 `/queue/**` 广播。

### 9.2 安全

- CONNECT：从 STOMP CONNECT 帧读取并验证 JWT，建立 Principal。
- SUBSCRIBE：验证当前用户对目标工作区及资源的访问权限。
- SEND：只允许白名单 `/app/**` 目的地，并校验消息内容与工作区权限。
- 连接重建后前端重新请求当前项目/看板/通知快照。

浏览器原生 WebSocket 握手不支持任意自定义请求头；本项目通过 STOMP CONNECT headers 传递访问令牌，不将 JWT 放入 URL 查询参数。

### 9.3 部署限制

MVP 使用单实例消息 Broker，不实现内存或共享 Presence/在线状态。不得宣称支持多实例实时状态一致性。以后扩容到多实例时，需增加 Broker Relay 或其他共享消息机制；如需要在线状态，再单独设计并迁移到 Redis 等共享存储。

## 10. 文档搜索

### 10.1 MVP 方案

以 PostgreSQL 为主要搜索存储，所有搜索 SQL 必须添加 `workspace_id` 过滤。根据检索验证采用以下能力组合：

- 使用 `pg_trgm` GIN 索引支持部分匹配和相似度搜索；已移除未使用的 FTS 表达式索引（V6）。
- 列表与搜索只投影前 1200 字符用于生成摘要，不把全文读入 API 响应；正文匹配仍在数据库内完成。
- 对中文语料建立 POC，覆盖标题、正文、短词、连续中文、局部匹配及特殊字符；1–2 字查询在数据量大时可能退化为过滤扫描，不能承诺 GIN 加速。

PostgreSQL `simple` 配置不等于完整中文分词方案，不能未经验证就承诺中文搜索效果。

### 10.2 扩展决策

若 POC 不满足预期，再评估 zhparser 或 Meilisearch。新增搜索引擎前必须记录 ADR（架构决策记录），明确中文召回效果、部署成本、索引同步、删除一致性及租户过滤策略。

## 11. Redis 缓存与限流

当前实现 Key：

```text
tf:member-role:{workspaceId}:{userId}    # MemberRoleCache；仅失效/观测，不参与授权事实
rate:auth:{scope}:ip:{ip}                # scope = register / login / refresh
rate:auth:{scope}:account:{sha256}       # 归一化账号 SHA-256
rate:search:user:{userId}
```

原则：

- Redis 不作为核心业务数据的唯一存储。
- 缓存 Key 包含工作区标识，避免不同租户缓存键混淆。
- 授权事实始终来自数据库；角色缓存当前仅保留为可观测组件，不决定权限。
- 登录、刷新、搜索等敏感端点按用户或 IP 限流；认证登录/注册同时按真实 IP 与归一化账号（SHA-256）维度计数。
- 限流使用 Redis Lua 原子执行 INCR + TTL，并修复丢失的 TTL；Redis 不可用时退化为本机固定窗口，不放行无限流量。
- 限流达到阈值返回 HTTP 429 和适当的 `Retry-After`。
- 项目缓存 `cache:project:{workspaceId}:{projectId}` 在 MVP 中明确不实现，不把 Redis 配置或成员角色缓存算作项目缓存；项目查询直接读取 PostgreSQL。若未来性能画像证明需要，再单独评审 Key、TTL/jitter、更新/删除 afterCommit 失效、租户隔离、降级与完整测试，文档与实现同步前不得宣称已有缓存。
- 内存 Presence 与未来多实例共享 Presence 也未在 MVP 实现；`presence:ws:*` 仅保留为未来扩展讨论，不写入当前 Key 清单。

## 12. 审计日志

审计日志至少记录：`workspace_id`、`actor_id`、`action`、`resource_type`、`resource_id`、关键变更摘要、`trace_id`、`created_at`。

审计范围包括工作区创建/修改/删除、成员角色变更、邀请创建/接受/撤销、项目关键修改、任务状态和负责人变更（字段 old/new）、文档编辑及权限敏感操作。访问令牌携带会话族标识 `sid`，登出/撤销/禁用后旧令牌在资源服务器校验时立即失效；历史通知按当前活跃成员与未删除工作区过滤。密码、Access Token、Refresh Token、Cookie、密钥等敏感信息不得写入审计或普通日志。

审计记录与关键业务变更应在同一事务内持久化，避免主操作成功而审计记录意外丢失。审计查询必须检查工作区和角色权限；已软删除工作区只允许最后一个 OWNER 通过显式授权查询，其他用户返回 404。

审计 `changes` 采用 action 级字段白名单（未登记 action 丢弃全部字段），并递归处理嵌套 Map、Iterable、数组和 POJO：丢弃新的敏感 key 变体、脱敏 Bearer/JWT 或 `password=...` 等疑似凭证值，限制嵌套深度、集合规模与字符串长度。审计写入不在业务事务之外补记。

## 13. 统一工程规范

- REST API 统一以 `/api` 为前缀，详见 [API.md](./API.md)。
- 时间使用 ISO-8601，API 统一使用 UTC 时间语义。
- 分页参数统一为 `page`、`size`、`sort`，明确页码从 0 还是 1 开始；本项目统一从 0 开始。
- Controller 使用请求/响应 DTO，不直接暴露 Entity。
- 所有写接口执行参数校验、权限检查和业务状态检查。
- 全局异常处理输出稳定错误码，不返回堆栈。
- 日志带 TraceId，不记录凭证或敏感个人数据。
- 数据库变更通过 Flyway。
- 新功能必须同步更新 API 文档、测试和相关 Markdown 文档。

### 13.1 TraceId 与日志关联

MVP 采用请求级关联 ID，不引入分布式链路追踪依赖：

- 入口用 Servlet `Filter` 生成 `traceId`（UUID）。仅当请求来自受信反向代理（Nginx 注入 `X-Request-Id`）时沿用该值，其余来源一律忽略并重新生成，防止客户端伪造或污染日志。
- `traceId` 写入 MDC 键 `traceId`，日志模式包含该字段；异步线程池必须显式传递 MDC 上下文。
- 响应体固定返回 `traceId`，同时通过响应头 `X-Request-Id` 返回。
- `audit_logs.trace_id` 与请求 `traceId` 一致，便于关联排查。
- 需要跨服务链路、Span 与上下文传播时，再引入 Micrometer Tracing 或 OpenTelemetry；该变更必须同步更新本文档第 2 节与 [DEPLOYMENT.md](./DEPLOYMENT.md)。

### 13.2 前端构建与路由分包

- 业务路由均按需加载；构建通过 Rolldown code splitting 将 Element Plus、Vue/Pinia/Router、Markdown 依赖拆为独立 vendor chunk，应用入口与路由 chunk 保持独立。
- 预算（minified JS）：入口与其余非 vendor chunk 均不超过 150 kB，Element Plus vendor chunk 不超过 1,000 kB；`npm run build && npm run check:bundle` 实际检查 dist。当前入口约 96 kB，Element Plus 约 989 kB，Markdown 约 88 kB；Element Plus 仍通过全量 `app.use` 引入，是明确记录的后续优化项，不通过只调高告警阈值假装解决。
- 新增构建产物或更改拆分规则必须重新运行构建和预算检查，并同步本节的数字与预算。

### 13.3 前端交互与可访问性

- 未知路由渲染 404 页面；页面加载遇到 403/404 跳转专用 `/403`、`/404` 页面并保留返回入口；其他 API 错误留在当前页展示错误与重试，不把全部错误统一重定向。审计页对无权限用户展示 403 页面。
- 文档搜索结果和任务关联文档标题通过 `?documentId=` 打开文档中心对应文档。文档中心监听 `/topic/workspaces/{id}/documents`，文档列表实时刷新；当前文档被远端更新时，查看态无脏数据才自动重载，编辑中的本地草稿保留并提示，删除事件对未保存草稿同样不覆盖。
- 看板任务卡片可聚焦（`tabindex=0`）、有键盘快捷键提示，`Alt+←/→` 移动到相邻状态列；拖拽结束或取消时清理拖拽状态。列/任务列表提供 ARIA 分组与列表角色，保留编辑、评论、历史、删除按钮的键盘可达性。
- 看板在窄屏横向滚动而非撑破页面；`.page` 扩至 1200px，全局 768/480px 断点收敛内边距与头部布局。E2E 覆盖 375/768/1440px 页面无横向溢出、375px 看板可横向滚动。

## 14. 非目标

MVP 不包含：微服务拆分、Spring Cloud、Kubernetes、RabbitMQ、Elasticsearch/OpenSearch、动态 RBAC 配置、AI Agent、原生移动端、订阅计费及多区域容灾。新增上述能力必须经过需求评审和架构决策，不得擅自扩大范围。

## 15. 关键验收基线

- 用户能够创建工作区并邀请成员。
- 跨工作区访问和跨工作区错误关联均被阻止。
- 任务状态机、排序与乐观锁工作正常。
- WebSocket CONNECT、SUBSCRIBE、SEND 分别执行授权。
- 业务数据与 Outbox 事件在同一事务写入。
- Outbox 重试及幂等机制通过测试。
- 中文搜索通过项目约定的 POC 测试语料。
- Flyway 可以从空库完成初始化。
- 核心业务具备自动化测试。

详细测试矩阵见 [TESTING.md](./TESTING.md)，运行与部署规则见 [DEPLOYMENT.md](./DEPLOYMENT.md)。
