-- V3: 项目/任务列表与看板查询的补充索引
-- 说明：V1 已建立项目与任务表结构，本迁移只补列表分页与看板排序需要的索引。

-- 项目列表：按工作区过滤、按创建时间倒序分页
CREATE INDEX idx_project_workspace_created
    ON projects (workspace_id, created_at DESC)
    WHERE deleted_at IS NULL;

-- 任务列表：按项目过滤、按创建时间倒序分页
CREATE INDEX idx_task_project_created
    ON tasks (workspace_id, project_id, created_at DESC)
    WHERE deleted_at IS NULL;
