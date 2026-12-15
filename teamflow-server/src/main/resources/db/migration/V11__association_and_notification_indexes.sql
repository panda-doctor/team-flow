-- 反向查询任务-文档关联按 (workspace_id, document_id) 定位。
CREATE INDEX idx_task_documents_workspace_document
    ON task_documents (workspace_id, document_id);

-- 通知查询始终按 user_id 过滤，旧 (workspace_id, user_id, created_at) 未读索引不匹配。
DROP INDEX IF EXISTS idx_notification_unread;

CREATE INDEX idx_notification_user_time
    ON notifications (user_id, created_at DESC, id DESC);

CREATE INDEX idx_notification_user_unread
    ON notifications (user_id, created_at DESC, id DESC)
    WHERE read_at IS NULL;
