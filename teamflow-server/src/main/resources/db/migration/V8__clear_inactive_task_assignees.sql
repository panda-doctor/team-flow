-- V8: 清理历史上已移除成员仍挂在活跃任务上的负责人，避免存量任务继续 400。
UPDATE tasks t
SET assignee_id = NULL, version = version + 1, updated_at = now()
WHERE t.assignee_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM workspace_members wm
      WHERE wm.workspace_id = t.workspace_id
        AND wm.user_id = t.assignee_id
        AND wm.deleted_at IS NULL
  );
