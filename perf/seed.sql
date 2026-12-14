-- 性能基线种子数据：1 个工作区、1 个项目、10,000 任务、10,000 文档、5 个账号
-- 账号密码均为 Password123（bcrypt 哈希与本地开发账号一致）
-- 可重复执行：已存在 perf-teamflow 工作区时不会重复插入任务/文档

INSERT INTO users (email, password_hash, display_name) VALUES
  ('perf-owner@teamflow.local', '$2a$10$B2S3PDyI9aD4qgaJMgc73uEbX6r0gBEpv93IcglufdWbRta5laeaS', 'Perf Owner'),
  ('perf-m1@teamflow.local',    '$2a$10$B2S3PDyI9aD4qgaJMgc73uEbX6r0gBEpv93IcglufdWbRta5laeaS', 'Perf Member 1'),
  ('perf-m2@teamflow.local',    '$2a$10$B2S3PDyI9aD4qgaJMgc73uEbX6r0gBEpv93IcglufdWbRta5laeaS', 'Perf Member 2'),
  ('perf-m3@teamflow.local',    '$2a$10$B2S3PDyI9aD4qgaJMgc73uEbX6r0gBEpv93IcglufdWbRta5laeaS', 'Perf Member 3'),
  ('perf-m4@teamflow.local',    '$2a$10$B2S3PDyI9aD4qgaJMgc73uEbX6r0gBEpv93IcglufdWbRta5laeaS', 'Perf Member 4')
ON CONFLICT (email) DO NOTHING;

INSERT INTO workspaces (name, description, owner_id)
SELECT 'perf-teamflow', 'performance baseline workspace', u.id
FROM users u
WHERE u.email = 'perf-owner@teamflow.local'
  AND NOT EXISTS (SELECT 1 FROM workspaces w WHERE w.name = 'perf-teamflow' AND w.deleted_at IS NULL);

INSERT INTO workspace_members (workspace_id, user_id, role)
SELECT w.id, u.id, 'OWNER'
FROM workspaces w
JOIN users u ON u.email = 'perf-owner@teamflow.local'
WHERE w.name = 'perf-teamflow' AND w.deleted_at IS NULL
ON CONFLICT (workspace_id, user_id) DO UPDATE SET role = 'OWNER', deleted_at = NULL;

INSERT INTO workspace_members (workspace_id, user_id, role)
SELECT w.id, u.id, 'MEMBER'
FROM workspaces w
JOIN users u ON u.email IN ('perf-m1@teamflow.local', 'perf-m2@teamflow.local',
                            'perf-m3@teamflow.local', 'perf-m4@teamflow.local')
WHERE w.name = 'perf-teamflow' AND w.deleted_at IS NULL
ON CONFLICT (workspace_id, user_id) DO UPDATE SET role = 'MEMBER', deleted_at = NULL;

INSERT INTO projects (workspace_id, name, description, status, owner_id, created_by)
SELECT w.id, 'perf-project', 'performance baseline project', 'ACTIVE', w.owner_id, w.owner_id
FROM workspaces w
WHERE w.name = 'perf-teamflow' AND w.deleted_at IS NULL
  AND NOT EXISTS (SELECT 1 FROM projects p
                  WHERE p.workspace_id = w.id AND p.name = 'perf-project' AND p.deleted_at IS NULL);

INSERT INTO tasks (workspace_id, project_id, title, description, status, priority, position, created_by)
SELECT w.id, p.id, 'Perf Task ' || g, 'perf benchmark task ' || g,
       (ARRAY['TODO','IN_PROGRESS','BLOCKED','DONE','CANCELLED'])[1 + (g % 5)],
       (ARRAY['LOW','MEDIUM','HIGH','URGENT'])[1 + (g % 4)],
       g * 1024, w.owner_id
FROM workspaces w
JOIN projects p ON p.workspace_id = w.id AND p.name = 'perf-project'
CROSS JOIN generate_series(1, 10000) g
WHERE w.name = 'perf-teamflow' AND w.deleted_at IS NULL
  AND NOT EXISTS (SELECT 1 FROM tasks t WHERE t.workspace_id = w.id);

INSERT INTO documents (workspace_id, title, content_md, created_by, updated_by)
SELECT w.id, 'Perf Doc ' || g,
       '# 文档 ' || g || E'\n中文检索关键词 性能基线 Release notes 第 ' || g || ' 篇',
       w.owner_id, w.owner_id
FROM workspaces w
CROSS JOIN generate_series(1, 10000) g
WHERE w.name = 'perf-teamflow' AND w.deleted_at IS NULL
  AND NOT EXISTS (SELECT 1 FROM documents d WHERE d.workspace_id = w.id);

ANALYZE tasks;
ANALYZE documents;
ANALYZE workspace_members;
