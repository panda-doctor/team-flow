-- TeamFlow V1: 基线 Schema
-- 依据 docs/TECHNICAL_DESIGN.md 5.1 / 5.2 / 5.7
-- 约定：
--   * 时间列统一 TIMESTAMPTZ，API 使用 UTC 语义
--   * 业务资源软删除（deleted_at），查询默认过滤
--   * 复合外键目标必须保留非部分唯一约束；部分唯一索引只用于非外键目标
--   * 枚举以 CHECK 约束兜底，取值与 com.teamflow.domain.enums 保持一致

CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE TABLE workspaces (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    owner_id    BIGINT       NOT NULL REFERENCES users (id),
    deleted_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_workspaces_owner ON workspaces (owner_id);

-- 成员表是 tasks.assignee_id 的复合外键目标，必须保留非部分唯一约束。
-- 移除成员采用软删除；重新邀请时复用原行并清除 deleted_at。
CREATE TABLE workspace_members (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id BIGINT      NOT NULL REFERENCES workspaces (id),
    user_id      BIGINT      NOT NULL REFERENCES users (id),
    role         VARCHAR(20) NOT NULL,
    joined_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at   TIMESTAMPTZ,
    CONSTRAINT uk_workspace_member UNIQUE (workspace_id, user_id),
    CONSTRAINT ck_workspace_member_role CHECK (role IN ('OWNER', 'ADMIN', 'MANAGER', 'MEMBER', 'VIEWER'))
);
CREATE INDEX idx_workspace_member_user ON workspace_members (user_id);

CREATE TABLE workspace_invitations (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id BIGINT       NOT NULL REFERENCES workspaces (id),
    email        VARCHAR(255) NOT NULL,
    role         VARCHAR(20)  NOT NULL,
    token_hash   VARCHAR(128) NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    accepted_at  TIMESTAMPTZ,
    revoked_at   TIMESTAMPTZ,
    created_by   BIGINT       NOT NULL REFERENCES users (id),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_invitation_token UNIQUE (token_hash),
    -- 邀请不接受 OWNER，所有权只能通过 transfer-ownership 转让
    CONSTRAINT ck_invitation_role CHECK (role IN ('ADMIN', 'MANAGER', 'MEMBER', 'VIEWER'))
);
-- 部分唯一索引：同一工作区同一邮箱只能有一个待处理邀请
CREATE UNIQUE INDEX uk_invitation_pending
    ON workspace_invitations (workspace_id, email)
    WHERE accepted_at IS NULL AND revoked_at IS NULL;
CREATE INDEX idx_invitation_workspace ON workspace_invitations (workspace_id, created_at DESC);

CREATE TABLE refresh_sessions (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES users (id),
    token_hash   VARCHAR(128) NOT NULL,
    token_family UUID         NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    revoked_at   TIMESTAMPTZ,
    last_used_at TIMESTAMPTZ,
    user_agent   VARCHAR(255),
    ip_address   INET,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_refresh_token UNIQUE (token_hash)
);
CREATE INDEX idx_refresh_session_user ON refresh_sessions (user_id, expires_at DESC);
CREATE INDEX idx_refresh_session_family ON refresh_sessions (token_family);

CREATE TABLE projects (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id BIGINT       NOT NULL REFERENCES workspaces (id),
    name         VARCHAR(120) NOT NULL,
    description  VARCHAR(1000),
    status       VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    owner_id     BIGINT,
    created_by   BIGINT       NOT NULL REFERENCES users (id),
    deleted_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_project_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT uk_project_workspace_id UNIQUE (workspace_id, id)
);
CREATE INDEX idx_project_workspace_status ON projects (workspace_id, status);

CREATE TABLE tasks (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id BIGINT       NOT NULL REFERENCES workspaces (id),
    project_id   BIGINT       NOT NULL,
    title        VARCHAR(200) NOT NULL,
    description  TEXT,
    status       VARCHAR(20)  NOT NULL DEFAULT 'TODO',
    priority     VARCHAR(20)  NOT NULL DEFAULT 'MEDIUM',
    assignee_id  BIGINT,
    due_date     DATE,
    position     BIGINT       NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_by   BIGINT       NOT NULL REFERENCES users (id),
    deleted_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_task_status CHECK (status IN ('TODO', 'IN_PROGRESS', 'BLOCKED', 'DONE', 'CANCELLED')),
    CONSTRAINT ck_task_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    CONSTRAINT uk_task_workspace_id UNIQUE (workspace_id, id),
    CONSTRAINT fk_task_project_workspace FOREIGN KEY (workspace_id, project_id)
        REFERENCES projects (workspace_id, id),
    CONSTRAINT fk_task_assignee_workspace_member FOREIGN KEY (workspace_id, assignee_id)
        REFERENCES workspace_members (workspace_id, user_id)
);
CREATE INDEX idx_task_board ON tasks (workspace_id, project_id, status, position, id);
CREATE INDEX idx_task_assignee_due ON tasks (workspace_id, assignee_id, due_date);

CREATE TABLE task_history (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id BIGINT      NOT NULL,
    task_id      BIGINT      NOT NULL,
    operator_id  BIGINT      NOT NULL REFERENCES users (id),
    old_status   VARCHAR(20),
    new_status   VARCHAR(20),
    remark       VARCHAR(500),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_task_history_task FOREIGN KEY (workspace_id, task_id)
        REFERENCES tasks (workspace_id, id)
);
CREATE INDEX idx_task_history_task ON task_history (workspace_id, task_id, created_at DESC);

CREATE TABLE comments (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id BIGINT      NOT NULL,
    task_id      BIGINT      NOT NULL,
    author_id    BIGINT      NOT NULL REFERENCES users (id),
    content      TEXT        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at   TIMESTAMPTZ,
    CONSTRAINT fk_comment_task FOREIGN KEY (workspace_id, task_id)
        REFERENCES tasks (workspace_id, id)
);
CREATE INDEX idx_comment_task ON comments (workspace_id, task_id, created_at DESC);

CREATE TABLE documents (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id BIGINT       NOT NULL REFERENCES workspaces (id),
    title        VARCHAR(200) NOT NULL,
    content_md   TEXT         NOT NULL DEFAULT '',
    created_by   BIGINT       NOT NULL REFERENCES users (id),
    updated_by   BIGINT       NOT NULL REFERENCES users (id),
    deleted_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_document_workspace_id UNIQUE (workspace_id, id)
);
CREATE INDEX idx_document_workspace ON documents (workspace_id, updated_at DESC);

CREATE TABLE task_documents (
    workspace_id BIGINT      NOT NULL,
    task_id      BIGINT      NOT NULL,
    document_id  BIGINT      NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (task_id, document_id),
    CONSTRAINT fk_task_document_task FOREIGN KEY (workspace_id, task_id)
        REFERENCES tasks (workspace_id, id),
    CONSTRAINT fk_task_document_document FOREIGN KEY (workspace_id, document_id)
        REFERENCES documents (workspace_id, id)
);

-- 通知幂等：一条事件对同一用户最多一条通知
CREATE TABLE notifications (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id    BIGINT      NOT NULL REFERENCES workspaces (id),
    user_id         BIGINT      NOT NULL REFERENCES users (id),
    source_event_id UUID        NOT NULL,
    type            VARCHAR(40) NOT NULL,
    payload_json    JSONB       NOT NULL DEFAULT '{}'::jsonb,
    read_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_notification_user_event UNIQUE (user_id, source_event_id),
    CONSTRAINT ck_notification_type CHECK (type IN (
        'TASK_ASSIGNED', 'TASK_STATUS_CHANGED', 'COMMENT_ADDED', 'INVITATION_ACCEPTED', 'MEMBER_ROLE_CHANGED'
    ))
);
CREATE INDEX idx_notification_unread ON notifications (workspace_id, user_id, created_at DESC)
    WHERE read_at IS NULL;

-- 审计日志不设 workspace 外键：工作区软删除后审计仍需保留并可查
CREATE TABLE audit_logs (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workspace_id  BIGINT      NOT NULL,
    actor_id      BIGINT,
    action        VARCHAR(80) NOT NULL,
    resource_type VARCHAR(40) NOT NULL,
    resource_id   BIGINT,
    changes_json  JSONB,
    trace_id      VARCHAR(64),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_workspace_time ON audit_logs (workspace_id, created_at DESC);

CREATE TABLE outbox_events (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id        UUID        NOT NULL,
    workspace_id    BIGINT,
    event_type      VARCHAR(80) NOT NULL,
    aggregate_id    BIGINT,
    payload         JSONB       NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count     INT         NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_outbox_event_id UNIQUE (event_id),
    CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'PUBLISHED', 'DEAD'))
);
CREATE INDEX idx_outbox_pending ON outbox_events (next_attempt_at) WHERE status = 'PENDING';
