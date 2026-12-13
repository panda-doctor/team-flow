# TeamFlow 数据模型（ER）

> 依据 `teamflow-server/src/main/resources/db/migration/V1__init.sql` 与 `V2__workspace_single_owner.sql`。
> 所有业务表使用 `TIMESTAMPTZ`（UTC 语义），软删除表含 `deleted_at`。

## 关系图

```mermaid
erDiagram
    users ||--o{ workspaces : owns
    users ||--o{ workspace_members : joins
    workspaces ||--o{ workspace_members : contains
    workspaces ||--o{ workspace_invitations : invites
    users ||--o{ refresh_sessions : owns
    workspaces ||--o{ projects : contains
    projects ||--o{ tasks : contains
    tasks ||--o{ task_history : records
    tasks ||--o{ comments : has
    workspaces ||--o{ documents : contains
    tasks ||--o{ task_documents : links
    documents ||--o{ task_documents : links
    users ||--o{ notifications : receives
    workspaces ||--o{ outbox_events : emits
```

## 表与关键字段

| 表 | 主要字段 | 关键约束 |
|---|---|---|
| `users` | id、email、password_hash、display_name、status | `email` 唯一；`status` CHECK（ACTIVE/DISABLED） |
| `workspaces` | id、name、description、owner_id、deleted_at | `owner_id` → users；软删除 |
| `workspace_members` | id、workspace_id、user_id、role、joined_at、deleted_at | `(workspace_id,user_id)` 唯一；`role` CHECK；V2 部分唯一索引保证单一 OWNER |
| `workspace_invitations` | id、workspace_id、email、role、token_hash、expires_at、accepted_at、revoked_at | `token_hash` 唯一；待处理邀请 `(workspace_id,email)` 部分唯一；角色不含 OWNER |
| `refresh_sessions` | id、user_id、token_hash、token_family、expires_at、revoked_at | `token_hash` 唯一；按 `user_id`、`token_family` 索引 |
| `projects` | id、workspace_id、name、status、owner_id、created_by、deleted_at | `(workspace_id,id)` 唯一（复合外键目标）；`status` CHECK |
| `tasks` | id、workspace_id、project_id、title、status、priority、assignee_id、due_date、position、version、deleted_at | `(workspace_id,id)` 唯一；复合外键指向 `projects` 与 `workspace_members` |
| `task_history` | id、workspace_id、task_id、operator_id、old_status、new_status、remark | 复合外键指向 `tasks`；不随任务软删除清理 |
| `comments` | id、workspace_id、task_id、author_id、content、deleted_at | 复合外键指向 `tasks`；软删除 |
| `documents` | id、workspace_id、title、content_md、created_by、updated_by、deleted_at | `(workspace_id,id)` 唯一；软删除 |
| `task_documents` | workspace_id、task_id、document_id | 主键 `(task_id,document_id)`；双复合外键保证同工作区 |
| `notifications` | id、workspace_id、user_id、source_event_id、type、payload_json、read_at | `(user_id,source_event_id)` 唯一（幂等） |
| `audit_logs` | id、workspace_id、actor_id、action、resource_type、resource_id、changes_json、trace_id | 不设 workspace 外键，审计保留 |
| `outbox_events` | id、event_id、workspace_id、event_type、aggregate_id、payload、status、retry_count、next_attempt_at | `event_id` 唯一；`status` CHECK（PENDING/PUBLISHED/DEAD） |

## 索引要点

- `idx_task_board (workspace_id, project_id, status, position, id)`：看板读取。
- `idx_task_assignee_due (workspace_id, assignee_id, due_date)`：我的任务。
- `idx_notification_unread ... WHERE read_at IS NULL`：未读通知。
- `idx_outbox_pending ... WHERE status = 'PENDING'`：Outbox 扫描。
- `uk_workspace_single_owner ... WHERE role = 'OWNER' AND deleted_at IS NULL`：单一 OWNER。

## 一致性说明

- 应用层所有工作区资源查询必须带 `workspace_id` 与 `deleted_at IS NULL`。
- `workspaces.owner_id` 与 OWNER 成员角色的一致性由转让事务保证，数据库无法跨表约束。
- 成员移除为软删除；重新邀请复用原行并清除 `deleted_at`，保持复合外键有效。
