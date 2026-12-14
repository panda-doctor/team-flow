# TeamFlow API 接口规范（API）

> 文档版本：v1.0  
> 状态：开发基线  
> 更新日期：2026-12-13  
> 关联文档：[TECHNICAL_DESIGN.md](./TECHNICAL_DESIGN.md)、[TESTING.md](./TESTING.md)

## 1. 通用约定

### 1.1 Base Path 与格式

- API 前缀：`/api`
- 数据格式：JSON，编码 UTF-8。
- 认证：`Authorization: Bearer <access_token>`，Refresh Token 使用安全 Cookie。
- 时间：ISO-8601，统一 UTC 语义，例如 `2026-12-20T10:00:00Z`。
- ID：由服务端生成；客户端不得自行指定操作者 ID 或可信租户 ID。
- 请求关联 ID：服务端为每个请求生成 `traceId`，写入响应体并通过响应头 `X-Request-Id` 返回；客户端传入的 `X-Request-Id` 仅在请求来自受信反向代理（Nginx 注入）时沿用，其余来源一律忽略并重新生成。
- 所有工作区业务端点均需验证当前用户属于目标工作区。

### 1.2 统一成功响应

```json
{
  "code": "SUCCESS",
  "message": "success",
  "data": {},
  "timestamp": "2026-12-20T10:00:00Z",
  "traceId": "5f7d..."
}
```

删除操作若返回 HTTP 204，则不返回响应体。分页响应示例：

```json
{
  "code": "SUCCESS",
  "message": "success",
  "data": {
    "items": [],
    "page": 0,
    "size": 20,
    "total": 0,
    "totalPages": 0
  },
  "timestamp": "2026-12-20T10:00:00Z",
  "traceId": "5f7d..."
}
```

### 1.3 统一错误响应

```json
{
  "code": "OPTIMISTIC_LOCK_CONFLICT",
  "message": "The resource has been modified. Refresh and retry.",
  "data": null,
  "timestamp": "2026-12-20T10:00:00Z",
  "traceId": "5f7d..."
}
```

### 1.4 HTTP 状态码

| HTTP | 语义 | 示例 |
|---|---|---|
| 200 | 请求成功 | 查询、修改 |
| 201 | 创建成功 | 新建工作区、项目、任务 |
| 204 | 成功且无响应体 | 删除、撤销操作 |
| 400 | 参数或请求格式错误 | DTO 校验失败 |
| 401 | 未认证 | Access Token 缺失或无效 |
| 403 | 无权限 | 角色不足、订阅无权访问 |
| 404 | 资源不存在或不可见 | 避免泄露其他租户资源存在性 |
| 409 | 业务冲突 | 版本冲突、重复邀请、非法状态转换 |
| 429 | 限流 | 认证或搜索请求过频 |
| 500 | 服务内部异常 | 未预期错误，返回 traceId |

### 1.4.1 认证与资源可见性语义

| 场景 | HTTP | code |
|---|---|---|
| 未携带或携带无效 Access Token | 401 | `UNAUTHENTICATED` |
| 已认证，但角色权限不足以执行该操作，且资源对调用方可见 | 403 | `FORBIDDEN` |
| 资源不存在 | 404 | `RESOURCE_NOT_FOUND` |
| 跨工作区访问其他租户资源 | 404 | `RESOURCE_NOT_FOUND` |

不得把所有授权失败统一成 404：资源可见但权限不足必须返回 403，否则前端无法区分"没有权限"与"资源不存在"。跨租户访问统一返回 404，避免暴露其他租户资源是否存在。

### 1.5 分页、排序与过滤

统一使用：

- `page`：页码，从 0 开始，默认 0。
- `size`：每页数量，默认 20，最大值由服务端限制，例如 100。
- `sort`：排序字段与方向，例如 `createdAt,desc`；只允许白名单字段。
- 过滤参数按资源定义，例如 `status`、`priority`、`assigneeId`、`q`。

不得将任意客户端字段直接拼接到 SQL `ORDER BY`。

### 1.6 删除语义

- 删除接口统一返回 204，无响应体。
- MVP 采用软删除：删除后资源对 API 立即不可见，再次读取或写入返回 404 `RESOURCE_NOT_FOUND`。
- 对同一资源重复执行删除返回 404，不返回成功。
- 级联删除由服务端在同一事务内完成，调用方不需要按依赖顺序逐个删除。
- MVP 不提供恢复接口；已删除数据仅用于审计与运维修复。

## 2. 认证与用户接口

| 方法 | 路径 | 说明 | 权限 |
|---|---|---|---|
| GET | `/api/auth/csrf` | 获取 CSRF Token（写入 XSRF-TOKEN Cookie） | 公开 |
| POST | `/api/auth/register` | 注册 | 公开，需限流 |
| POST | `/api/auth/login` | 登录 | 公开，需限流 |
| POST | `/api/auth/refresh` | 刷新令牌 | Refresh Cookie + CSRF 策略 |
| POST | `/api/auth/logout` | 当前会话登出 | 已认证 |
| GET | `/api/users/me` | 当前用户信息 | 已认证 |
| PATCH | `/api/users/me` | 修改当前用户资料 | 已认证 |
| GET | `/api/users/sessions` | 当前用户登录会话列表 | 已认证 |
| DELETE | `/api/users/sessions/{sessionId}` | 撤销指定会话 | 已认证且只能撤销自己的会话 |

### 2.1 注册请求

`POST /api/auth/register`

```json
{
  "email": "user@example.com",
  "password": "StrongPassword123!",
  "displayName": "Alex"
}
```

规则：邮箱唯一；密码满足服务端密码策略；密码只保存哈希；错误响应不得暴露密码或敏感内部细节。

### 2.2 登录请求

`POST /api/auth/login`

```json
{
  "email": "user@example.com",
  "password": "StrongPassword123!"
}
```

成功后返回 Access Token，并通过 `Set-Cookie` 设置 Refresh Token。Access Token 不应写入 URL 或日志。

### 2.3 刷新请求

`POST /api/auth/refresh`

- 从 HttpOnly Cookie 读取 Refresh Token。
- 验证会话、令牌哈希、过期时间和撤销状态。
- 原子执行 Refresh Token Rotation。
- 返回新 Access Token 并更新 Refresh Cookie。
- 重放已使用的旧 Refresh Token 时按令牌族策略撤销会话。

### 2.4 登出请求

`POST /api/auth/logout`

撤销当前会话，清理 Refresh Cookie。接口应支持幂等调用。

### 2.5 CSRF 约定

- `POST /api/auth/refresh` 与 `POST /api/auth/logout` 依赖 Cookie，必须携带 `X-XSRF-TOKEN` 头，缺失或与 Cookie 不一致返回 403。
- 令牌通过 `GET /api/auth/csrf` 获取；响应同时设置非 HttpOnly 的 `XSRF-TOKEN` Cookie，浏览器端可直接从 Cookie 读取后回传同名头。
- 注册、登录使用 JSON 请求体且不依赖 Cookie，不校验 CSRF。

## 3. 工作区与成员接口

| 方法 | 路径 | 说明 | 最低权限 |
|---|---|---|---|
| POST | `/api/workspaces` | 创建工作区 | 已认证 |
| GET | `/api/workspaces` | 当前用户工作区列表 | 已认证 |
| GET | `/api/workspaces/{workspaceId}` | 工作区详情 | 成员 |
| PUT | `/api/workspaces/{workspaceId}` | 修改工作区 | OWNER/ADMIN |
| DELETE | `/api/workspaces/{workspaceId}` | 删除工作区 | OWNER |
| POST | `/api/workspaces/{workspaceId}/transfer-ownership` | 转让所有权 | OWNER |
| GET | `/api/workspaces/{workspaceId}/members` | 成员列表 | 成员 |
| PATCH | `/api/workspaces/{workspaceId}/members/{userId}` | 修改成员角色 | OWNER/ADMIN，受角色规则约束 |
| DELETE | `/api/workspaces/{workspaceId}/members/{userId}` | 移除成员 | OWNER/ADMIN，受角色规则约束 |
| POST | `/api/workspaces/{workspaceId}/invitations` | 创建邀请 | OWNER/ADMIN |
| GET | `/api/workspaces/{workspaceId}/invitations` | 邀请列表 | OWNER/ADMIN |
| DELETE | `/api/workspaces/{workspaceId}/invitations/{invitationId}` | 撤销邀请 | OWNER/ADMIN |
| POST | `/api/invitations/{token}/accept` | 接受邀请 | 登录用户，邮箱必须符合邀请约束 |

### 3.1 创建工作区

`POST /api/workspaces`

```json
{
  "name": "Product Team",
  "description": "Product delivery workspace"
}
```

服务端自动将当前用户设置为 OWNER，并在同一事务中创建工作区和成员关系。

### 3.2 创建成员邀请

`POST /api/workspaces/{workspaceId}/invitations`

```json
{
  "email": "member@example.com",
  "role": "MEMBER"
}
```

服务端生成不可预测的随机 Token，数据库只保存 Token Hash，返回或发送邀请链接时不得将原始 Token 写入日志。邀请必须有有效期、撤销状态和一次性接受约束。

### 3.3 接受邀请

`POST /api/invitations/{token}/accept`

```json
{}
```

服务端验证 Token、有效期、撤销状态、邮箱匹配和当前用户身份，在事务中创建成员关系并标记邀请已接受。

## 4. 项目接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/workspaces/{workspaceId}/projects` | 项目分页列表 |
| POST | `/api/workspaces/{workspaceId}/projects` | 创建项目 |
| GET | `/api/workspaces/{workspaceId}/projects/{projectId}` | 项目详情 |
| PUT | `/api/workspaces/{workspaceId}/projects/{projectId}` | 更新项目 |
| DELETE | `/api/workspaces/{workspaceId}/projects/{projectId}` | 删除项目 |

### 4.1 创建项目

```json
{
  "name": "Website Renewal",
  "description": "Renew the public website",
  "status": "ACTIVE"
}
```

`workspaceId` 来自路径，但必须结合当前已认证用户重新校验。项目 owner/creator 等身份字段由服务端生成或验证，不信任客户端直接指定。

## 5. 任务接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/workspaces/{workspaceId}/projects/{projectId}/tasks` | 项目任务分页列表/看板数据 |
| POST | `/api/workspaces/{workspaceId}/projects/{projectId}/tasks` | 创建任务 |
| GET | `/api/workspaces/{workspaceId}/tasks/{taskId}` | 任务详情 |
| PUT | `/api/workspaces/{workspaceId}/tasks/{taskId}` | 更新任务 |
| PATCH | `/api/workspaces/{workspaceId}/tasks/{taskId}/move` | 移动任务或调整排序 |
| DELETE | `/api/workspaces/{workspaceId}/tasks/{taskId}` | 删除任务 |
| GET | `/api/workspaces/{workspaceId}/tasks/{taskId}/history` | 任务历史 |

### 5.1 创建任务

```json
{
  "title": "Implement login page",
  "description": "Build login form and validation",
  "priority": "HIGH",
  "assigneeId": 23,
  "dueDate": "2027-01-10"
}
```

服务端设置 `workspaceId`、`projectId`、创建人、初始状态 `TODO`、初始 position 和 version，不允许客户端覆盖这些可信字段。

### 5.2 更新任务

```json
{
  "title": "Implement login and registration",
  "description": "Add validation and error states",
  "priority": "HIGH",
  "assigneeId": 23,
  "dueDate": "2027-01-12",
  "version": 4
}
```

客户端提交最新读取到的 `version`。服务器使用乐观锁更新；版本不匹配返回 409。

更新为 PUT 全量语义：`title`、`priority`、`version` 必填；`description`、`assigneeId`、`dueDate` 传 `null` 表示清空，不会保留旧值。缺少必填字段返回 400 `VALIDATION_ERROR`。

### 5.3 移动任务

`PATCH /api/workspaces/{workspaceId}/tasks/{taskId}/move`

```json
{
  "targetStatus": "IN_PROGRESS",
  "targetPosition": 2048,
  "version": 4
}
```

服务器必须校验状态转换、目标列/项目归属、工作区成员权限、排序规则和版本号。跨项目移动如不属于 MVP，不得通过此接口隐式支持。

### 5.4 任务状态

允许值：`TODO`、`IN_PROGRESS`、`BLOCKED`、`DONE`、`CANCELLED`。转换矩阵详见 [TECHNICAL_DESIGN.md](./TECHNICAL_DESIGN.md) 的任务状态机章节。非法状态转换返回 409 `INVALID_STATE_TRANSITION`；请求格式或参数错误仍返回 400 `VALIDATION_ERROR`。

## 6. 评论接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/workspaces/{workspaceId}/tasks/{taskId}/comments` | 评论分页列表 |
| POST | `/api/workspaces/{workspaceId}/tasks/{taskId}/comments` | 创建评论 |
| DELETE | `/api/workspaces/{workspaceId}/tasks/{taskId}/comments/{commentId}` | 删除评论（按角色及作者策略授权） |

创建评论请求：

```json
{
  "content": "The API implementation is ready for review."
}
```

作者 ID、工作区 ID、任务 ID 均由服务端上下文和路径校验生成，不能接受客户端伪造。

## 7. 文档与搜索接口

文档更新使用乐观锁：请求体必须携带最近一次读取到的 `version`，版本不匹配返回 409 `OPTIMISTIC_LOCK_CONFLICT`；`version` 由文档详情/列表接口返回。

文档列表与搜索返回摘要（`summary`，不含 `contentMd`）；完整正文通过文档详情接口按需加载。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/workspaces/{workspaceId}/documents` | 文档分页列表 |
| POST | `/api/workspaces/{workspaceId}/documents` | 创建文档 |
| GET | `/api/workspaces/{workspaceId}/documents/{documentId}` | 文档详情 |
| PUT | `/api/workspaces/{workspaceId}/documents/{documentId}` | 更新文档 |
| DELETE | `/api/workspaces/{workspaceId}/documents/{documentId}` | 删除文档 |
| GET | `/api/workspaces/{workspaceId}/documents/search` | 搜索文档 |
| POST | `/api/workspaces/{workspaceId}/tasks/{taskId}/documents/{documentId}` | 关联任务文档 |
| DELETE | `/api/workspaces/{workspaceId}/tasks/{taskId}/documents/{documentId}` | 解除关联 |

### 7.1 创建文档

```json
{
  "title": "Team Coding Guidelines",
  "contentMd": "# Coding Guidelines\n\nUse clear module boundaries."
}
```

### 7.2 搜索文档

`GET /api/workspaces/{workspaceId}/documents/search?q=release&page=0&size=20`

- `q` 必填并限制长度。
- 搜索结果必须按 `workspaceId` 过滤。
- 搜索排序规则由后端统一定义。
- 对中文查询的实际检索能力以 POC 和测试语料为准，不得假设 `simple` 配置实现完整分词。

### 7.3 关联文档

关联前必须同时校验任务与文档属于同一个工作区；数据库使用复合外键保护数据完整性。

## 8. 通知与审计接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/notifications` | 当前用户通知分页列表 |
| GET | `/api/notifications/unread-count` | 当前用户未读数量 |
| PATCH | `/api/notifications/{notificationId}/read` | 标记单条已读 |
| PATCH | `/api/notifications/read-all` | 当前用户全部已读 |
| GET | `/api/workspaces/{workspaceId}/audit-logs` | 工作区审计日志 |

通知查询必须绑定当前用户身份。审计日志只能由允许的角色读取。不得仅凭前端传入的 userId 查询其他用户通知。

## 9. WebSocket/STOMP 协议

### 9.1 连接端点

- WebSocket endpoint：`/ws`
- STOMP CONNECT header：`Authorization: Bearer <access_token>`
- 令牌在服务端 `ChannelInterceptor` 中验证。
- 不允许将 JWT 放在 URL 查询参数中。

### 9.2 订阅目的地

| Destination | 用途 | 授权要求 |
|---|---|---|
| `/topic/workspaces/{workspaceId}/tasks` | 工作区任务事件 | 必须为工作区成员且有读取权限 |
| `/topic/workspaces/{workspaceId}/comments` | 工作区评论事件 | 必须为工作区成员且有读取权限 |
| `/user/queue/notifications` | 当前用户通知 | 只允许服务端按 Principal 投递 |
| `/user/queue/workspace-events` | 保留目的地 | 当前版本未使用；工作区事件统一走 `/topic/workspaces/{id}/*` |

客户端发送目的地采用受控 `/app/**` 白名单；客户端不得向 `/topic/**` 直接发送广播消息。

### 9.3 事件格式

```json
{
  "eventId": "uuid",
  "type": "TASK_UPDATED",
  "workspaceId": 12,
  "resourceType": "TASK",
  "resourceId": 1001,
  "actorId": 23,
  "occurredAt": "2027-01-05T12:00:00Z",
  "payload": {
    "status": "IN_PROGRESS",
    "version": 5
  }
}
```

事件不应包含不必要的敏感信息。前端收到事件后，根据资源和事件类型刷新对应查询缓存；断线重连后重新通过 REST API 获取快照。

## 10. 错误码约定

| HTTP | code | 说明 |
|---|---|---|
| 400 | `VALIDATION_ERROR` | 参数校验失败 |
| 401 | `UNAUTHENTICATED` | 未认证或 Token 无效 |
| 403 | `FORBIDDEN` | 已认证但角色或权限不足（资源可见） |
| 404 | `RESOURCE_NOT_FOUND` | 资源不存在，或跨工作区访问不可见 |
| 409 | `OPTIMISTIC_LOCK_CONFLICT` | 乐观锁版本冲突 |
| 409 | `INVALID_STATE_TRANSITION` | 当前任务状态不允许转换到目标状态 |
| 409 | `BUSINESS_CONFLICT` | 重复、状态或唯一约束冲突 |
| 429 | `RATE_LIMITED` | 触发限流 |
| 500 | `INTERNAL_ERROR` | 未预期服务异常 |

错误消息面向调用方，不应暴露 SQL、堆栈、Token、密钥或其他内部信息。

## 11. API 实施要求

每个接口合并前必须满足：

- OpenAPI 描述已更新。
- 请求 DTO 有参数校验。
- 权限规则明确并在后端执行。
- 工作区资源归属经过校验。
- 错误码和 HTTP 状态码符合约定。
- 正常、异常、越权测试齐全。
- TraceId 可用于定位服务端日志。
- 不返回密码哈希、Token、内部实体字段或未授权数据。
