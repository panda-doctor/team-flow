# TeamFlow 项目开发总纲

> 项目版本：v1.0  
> 文档状态：正式开发基线  
> 更新日期：2026-12-13  
> 项目名称：TeamFlow——多租户团队协作与任务管理平台

## 1. 总纲定位

本文件是 TeamFlow 项目范围、开发目标、技术方向、里程碑和最终交付的总纲。具体实施细节分别维护在 `TECHNICAL_DESIGN.md`、`API.md`、`DEPLOYMENT.md` 和 `TESTING.md`。

- 技术架构、数据库、安全、模块设计：见 [TECHNICAL_DESIGN.md](TECHNICAL_DESIGN.md)。
- REST API、请求响应、错误码、STOMP 协议：见 [API.md](API.md)。
- Docker、Nginx、环境变量、CI/CD、备份运维：见 [DEPLOYMENT.md](DEPLOYMENT.md)。
- 单元测试、集成测试、权限测试、并发测试、E2E 与验收：见 [TESTING.md](TESTING.md)。

本总纲定义项目边界。详细文档不得自行引入与本总纲不一致的技术选型或功能范围；出现冲突时先提出变更并同步更新相关文档。实现中需要的依赖与工具必须登记到第 3 节技术栈清单（区分核心框架、配套依赖与开发测试工具），避免关键依赖只出现在详细文档中。

## 2. 项目定位

TeamFlow 面向中小型团队和企业组织，提供工作区管理、项目管理、任务看板、实时协作、团队文档、通知与操作审计能力。项目采用前后端分离和模块化单体架构，重点体现 Java 后端工程、权限与多租户设计、数据库能力、实时协作以及工程化交付。

### 2.1 核心业务闭环

```text
用户注册/登录
      ↓
创建工作区
      ↓
邀请团队成员并分配角色
      ↓
创建项目
      ↓
创建和分配任务
      ↓
看板拖拽与状态流转
      ↓
评论和实时通知
      ↓
创建/搜索团队文档
      ↓
查看任务历史与操作审计
```

### 2.2 项目目标

| 目标 | 验收方向 |
|---|---|
| 业务完整 | 工作区、成员、项目、任务、评论、文档等业务可端到端运行 |
| 安全可靠 | 工作区级数据隔离、固定角色 RBAC、资源级权限校验 |
| 并发控制 | 任务状态机、排序与乐观锁 |
| 实时协作 | WebSocket/STOMP 事件通知与断线后数据恢复 |
| 事件一致性 | Transactional Outbox、失败重试与幂等处理 |
| 搜索能力 | PostgreSQL 搜索方案通过中文 POC 验证 |
| 工程交付 | 自动化测试、Docker Compose、Nginx、GitHub Actions |

## 3. 冻结技术栈

| 层级 | 技术选择 | 版本基线 |
|---|---|---|
| 开发语言 | Java 21 LTS | 编译目标固定 21 |
| 后端框架 | Spring Boot | 4.1.3 |
| Spring 安全 | Spring Security | 7.1.x（由 Spring Boot BOM 管理） |
| Spring 框架 | Spring Framework | 7.0.x（由 Spring Boot BOM 管理） |
| 持久层 | mybatis-spring-boot-starter | 4.1.0（MyBatis Core 3.5.19、mybatis-spring 4.1.0） |
| 数据库 | PostgreSQL | 17（JDBC 驱动 42.7.14，由 BOM 管理） |
| 缓存 | Redis | 7 |
| 实时通信 | Spring WebSocket + STOMP | 随 Spring Framework |
| 数据迁移 | Flyway | 12.4.0（由 BOM 管理） |
| JSON 序列化 | Jackson 3 | 3.1.8（由 BOM 管理） |
| 后端测试 | JUnit 5、Mockito、MockMvc、Testcontainers | Testcontainers 2.0.5（由 BOM 管理，模块坐标使用 2.x 命名） |
| 前端框架 | Vue 3 + TypeScript + Vite | 以 `package-lock.json` 锁定 |
| UI | Element Plus | 以 `package-lock.json` 锁定 |
| 状态管理 | Pinia | 以 `package-lock.json` 锁定 |
| 前端测试 | Vitest + Playwright | 以 `package-lock.json` 锁定 |
| 部署 | Docker Compose + Nginx | 镜像锁定版本或 digest |
| CI/CD | GitHub Actions | — |

### 3.1 配套依赖与工具

以下组件与核心框架同属基线，必须登记，不得散落在详细文档中而不在总纲出现：

| 类别 | 组件 | 用途 | 必要性 | 版本约束 |
|---|---|---|---|---|
| 后端配套 | Spring Boot Actuator、Micrometer | 健康检查与指标采集 | 必需 | 由 BOM 管理 |
| 后端配套 | spring-boot-starter-oauth2-resource-server | JWT 资源服务器（HS256 校验） | 必需 | 由 BOM 管理 |
| 后端配套 | springdoc-openapi-starter-webmvc-ui | OpenAPI 文档与调试 | 必需 | 3.3.0（显式指定） |
| 后端配套 | Micrometer Tracing / OpenTelemetry | 分布式链路追踪 | 可选（后续增强） | 引入时登记 |
| 前端配套 | Vue Router | 路由与路由守卫 | 必需 | 以 `package-lock.json` 锁定 |
| 前端配套 | Axios | HTTP 客户端与 401 刷新 | 必需 | 以 `package-lock.json` 锁定 |
| 开发工具 | ESLint | 前端静态检查 | 必需（CI 门禁） | 以 `package-lock.json` 锁定 |
| 测试工具 | k6 | 性能测试 | 可选（第五周按需） | 固定版本 |
| 测试工具 | ArchUnit | 分层依赖与模块边界检查 | 可选 | 随后端依赖锁定 |

版本要求：Spring 生态依赖统一由 Spring Boot BOM 管理；MyBatis Starter、Springdoc 等需显式指定版本的组件必须在工程初始化时验证与 Boot 4.1.3 的兼容性。具体版本以构建通过、集成测试通过的锁定依赖为准，调整须同步更新本文档与 `TECHNICAL_DESIGN.md`。

## 4. 功能范围

### 4.1 MVP 必须实现

1. 用户注册、登录、登出、Refresh Token Rotation、会话撤销。
2. 工作区创建、切换、成员管理、邀请、接受邀请、撤销邀请。
3. 固定角色：OWNER、ADMIN、MANAGER、MEMBER、VIEWER。
4. 项目创建、修改、查询和删除。
5. 任务 CRUD、优先级、负责人、截止日期、看板拖拽、任务排序。
6. 任务状态机、乐观锁和任务历史。
7. 任务评论和实时通知。
8. WebSocket/STOMP 连接认证、订阅授权、消息目的地控制。
9. Markdown 文档 CRUD、文档与任务关联、文档搜索。
10. 操作审计、Outbox 可靠事件投递。
11. Redis 缓存与限流。
12. 自动化测试、容器化部署、CI/CD、日志与健康检查。

### 4.2 MVP 非目标

- 微服务、Spring Cloud、Kubernetes。
- RabbitMQ、Elasticsearch/OpenSearch 等额外中间件。
- 动态 RBAC 角色编辑器。
- AI Agent、AI 知识问答。
- 原生移动 App。
- 订阅计费、多区域容灾。

新增非目标范围内的能力必须经过需求评审，不得为了堆叠技术名词打断核心交付。

## 5. 关键架构约束

1. 采用模块化单体，按业务模块划分代码边界。
2. 所有工作区业务资源关联 `workspace_id`。
3. 所有业务查询显式带工作区条件，并执行资源级权限校验。
4. PostgreSQL 复合唯一约束与复合外键防止跨工作区错误关联。
5. 前端权限控制不代替后端授权。
6. 任务状态只能通过状态机变更，写操作使用乐观锁。
7. 业务修改、任务历史、关键审计与 Outbox 事件按事务规则写入。
8. Outbox 采用至少一次投递，消费者必须幂等。
9. WebSocket 只发送事件通知，PostgreSQL 是数据事实源。
10. MVP 只支持单实例实时 Broker，不宣称多实例 Presence 一致性。
11. 中文搜索必须经过 POC，不能将 PostgreSQL `simple` 配置描述为完整中文分词。
12. 数据库结构变更统一通过 Flyway。
13. 业务资源统一软删除（`deleted_at`），查询默认过滤已删除数据；复合外键目标保留非部分唯一约束，非外键目标可按需使用部分唯一索引。
14. 看板列内排序使用 PostgreSQL 事务级 advisory lock 串行化，不依赖进程内锁或多实例内存状态。

详细要求以 `TECHNICAL_DESIGN.md` 为准。

## 6. 六周开发里程碑

| 周次 | 日期 | 主题 | 主要交付 |
|---|---|---|---|
| W1 | 2026-12-14 至 2026-12-20 | 工程初始化、认证与租户权限 | 工程骨架、登录、工作区、成员、RBAC、跨租户测试 |
| W2 | 2026-12-21 至 2026-12-27 | 项目与任务 | 项目 CRUD、任务 CRUD、状态机、排序、乐观锁 |
| W3 | 2026-12-28 至 2027-01-03 | 实时协作 | WebSocket/STOMP、评论、通知、Outbox、订阅鉴权 |
| W4 | 2027-01-04 至 2027-01-10 | 文档与搜索 | Markdown 文档、任务关联、中文搜索 POC、审计、缓存 |
| W5 | 2027-01-11 至 2027-01-17 | 联调与质量 | 前后端联调、Testcontainers、并发测试、Playwright、性能测试 |
| W6 | 2027-01-18 至 2027-01-24 | 部署与交付 | Docker、Nginx、HTTPS、CI/CD、监控、文档和演示材料 |

### 6.1 周交付原则

每周必须交付可运行代码，不以只完成设计文档或静态页面作为开发完成。一个功能进入完成状态前，必须具备数据库迁移、后端接口、权限验证、前端交互、必要测试和文档更新。

## 7. 项目验收指标

以下均为待验证目标，不代表当前已经达到：

| 指标 | 目标 |
|---|---|
| 核心模块测试覆盖率 | ≥ 70% |
| 跨工作区隔离 | 关键越权测试全部通过 |
| 任务列表接口 P95 | ≤ 200ms |
| 文档搜索接口 P95 | ≤ 300ms |
| E2E | 核心业务主流程通过 |
| 部署 | Docker Compose 可启动，健康检查正常 |
| CI | 后端、前端检查与测试门禁通过 |
| 运维 | 数据库备份及恢复演练通过 |

性能数据必须附测试环境、数据规模、并发数、缓存状态及测试报告。测试细则见 `TESTING.md`。

## 8. 最终交付物

- 前后端完整源码。
- Flyway 数据库迁移脚本与 ER 图。
- 技术设计文档、API 文档、部署文档、测试文档。
- 自动化测试代码与测试报告。
- Docker Compose、Dockerfile、Nginx 配置。
- GitHub Actions CI/CD 工作流。
- README、架构图、演示数据与操作说明。
- 可访问的演示环境或部署说明。
- 项目演示视频与真实性能测试记录。

## 9. 开发与变更管理

- 本总纲和 `docs/` 下四份文档作为项目文档基线。
- 变更技术栈、数据模型、权限策略、API 路径或 MVP 范围时，必须同步更新相关文档。
- 不允许 AI Agent 自行删除测试、绕过权限、硬编码凭证或擅自引入非目标中间件。
- 新功能开发前先检查现有模块与 API，避免重复实现。
- 每次阶段性完成都要运行测试并更新进度记录。
- 所有性能与质量指标必须有测试证据，不允许编造。

## 10. 文档导航

| 文件 | 维护内容 |
|---|---|
| `PROJECT_PLAN.md` | 项目目标、范围、技术栈、里程碑和最终交付总纲 |
| `TECHNICAL_DESIGN.md` | 架构、模块、领域模型、数据库、安全、缓存、实时通信、Outbox |
| `API.md` | REST API、DTO 示例、错误码、STOMP 协议 |
| `DEPLOYMENT.md` | 环境变量、Docker、Nginx、CI/CD、监控、备份恢复 |
| `TESTING.md` | 测试策略、测试矩阵、性能目标、质量门禁和 Definition of Done |
| `ADR.md` | 已裁决的架构与实现决策记录 |
| `ER.md` | 数据模型、表结构与关键约束 |
| `DEVELOPMENT_PROGRESS.md` | 逐日开发进度、测试证据与阻塞项 |
| `TeamFlow_42天逐日开发实施计划.md` | 42 天逐日任务、交付物与验收条件 |

本文件及上述文档均位于 `docs/` 目录，链接使用同目录相对路径；若调整文件位置，必须同步修正全部链接。
