# TeamFlow 数据模型（ER）

> 依据 `teamflow-server/src/main/resources/db/migration/V1`–`V11` 迁移；文档摘要投影限制在查询层实现。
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
| `projects` | id、workspace_id、name、status、owner_id、created_by、deleted_at | `(workspace_id,id)` 唯一（复合外键目标）；`status` CHECK；V10 起 `owner_id NOT NULL`、`fk_project_owner` 与 `ck_project_owner_creator`（owner 固定等于创建者） |
| `tasks` | id、workspace_id、project_id、title、status、priority、assignee_id、due_date、position、version、deleted_at | `(workspace_id,id)` 唯一；复合外键指向 `projects` 与 `workspace_members` |
| `task_history` | id、workspace_id、task_id、operator_id、old_status、new_status、remark | 复合外键指向 `tasks`；不随任务软删除清理 |
| `comments` | id、workspace_id、task_id、author_id、content、deleted_at | 复合外键指向 `tasks`；软删除 |
| `documents` | id、workspace_id、title、content_md、created_by、updated_by、deleted_at | `(workspace_id,id)` 唯一；软删除 |
| `task_documents` | workspace_id、task_id、document_id | 主键 `(task_id,document_id)`；双复合外键保证同工作区；V11 增加 `(workspace_id, document_id)` 反向索引 |
| `notifications` | id、workspace_id、user_id、source_event_id、type、payload_json、read_at | `(user_id,source_event_id)` 唯一（幂等） |
| `audit_logs` | id、workspace_id、actor_id、action、resource_type、resource_id、changes_json、trace_id | 不设 workspace 外键，审计保留 |
| `outbox_events` | id、event_id、workspace_id、event_type、aggregate_id、payload、status、retry_count、next_attempt_at、lease_token、last_error、published_at | `event_id` 唯一；`status` CHECK（PENDING/PUBLISHED/DEAD）；V7 增加租约与失败原因 |

## 索引要点

- `idx_task_board (workspace_id, project_id, status, position, id)`：看板读取。
- `idx_task_assignee_due (workspace_id, assignee_id, due_date)`：我的任务。
- `idx_task_documents_workspace_document (workspace_id, document_id)`：按文档反查关联任务。
- `idx_notification_user_time (user_id, created_at DESC, id DESC)`：当前用户通知列表。
- `idx_notification_user_unread (user_id, created_at DESC, id DESC) WHERE read_at IS NULL`：未读计数。
- `idx_outbox_pending ... WHERE status = 'PENDING'`：Outbox 扫描。
- `uk_workspace_single_owner ... WHERE role = 'OWNER' AND deleted_at IS NULL`：单一 OWNER。

## 一致性说明

- 应用层所有工作区资源查询必须带 `workspace_id` 与 `deleted_at IS NULL`。
- `workspaces.owner_id` 与 OWNER 成员角色的一致性由转让事务保证，数据库无法跨表约束。
- 成员移除为软删除；重新邀请复用原行并清除 `deleted_at`，保持复合外键有效。
- 成员移除会清空其在活跃任务上的负责人并递增任务 version；V8 清理历史上已指向软删成员的负责人。
- V9 清理历史 `COMMENT_ADDED` 通知与待投递 Outbox 数据中的评论摘录（`excerpt`），评论通知仅保留任务/评论标识与安全提示文案。
- V10 将 `projects.owner_id` 回填为创建者并建立非空、用户外键与 `owner_id = created_by` 约束；项目负责人固定为创建者，MVP 不提供独立指派。
- V11 移除旧的 workspace 前缀通知未读索引，新增用户维度列表/未读索引和任务-文档反向索引；任务/文档软删除后的关联保留并监控，不自动清理。
