-- H05 隔离基线查询计划；workspace_id=1 / project_id=1 由 perf/seed.sql 在全新 perfdb_h05 中生成。
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, status, position
FROM tasks
WHERE workspace_id = 1 AND project_id = 1 AND deleted_at IS NULL
ORDER BY position, id
LIMIT 100;

EXPLAIN (ANALYZE, BUFFERS)
SELECT id
FROM documents
WHERE workspace_id = 1 AND deleted_at IS NULL
  AND (title ILIKE '%Release%' ESCAPE '\' OR content_md ILIKE '%Release%' ESCAPE '\')
ORDER BY similarity(title, 'Release') DESC, updated_at DESC, id DESC
LIMIT 20;
