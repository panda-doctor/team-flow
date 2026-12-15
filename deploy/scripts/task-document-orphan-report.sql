-- 运维监控：统计 workspace 下因任务/文档软删除而不再可见的 task_documents 关联。
-- MVP 不做自动物理清理；关联历史保留，API 按任务/文档可见性过滤。
-- 用法：psql -U <db_user> -d <db_name> -f task-document-orphan-report.sql
-- 若容量评估后确认需要清理，先备份并由运维人工确认范围，再执行受控 DELETE。
SELECT td.workspace_id,
       COUNT(*) AS total_associations,
       COUNT(*) FILTER (WHERE t.deleted_at IS NOT NULL OR d.deleted_at IS NOT NULL) AS orphaned_associations
FROM task_documents td
JOIN tasks t ON t.workspace_id = td.workspace_id AND t.id = td.task_id
JOIN documents d ON d.workspace_id = td.workspace_id AND d.id = td.document_id
GROUP BY td.workspace_id
HAVING COUNT(*) FILTER (WHERE t.deleted_at IS NOT NULL OR d.deleted_at IS NOT NULL) > 0
ORDER BY orphaned_associations DESC, td.workspace_id;
