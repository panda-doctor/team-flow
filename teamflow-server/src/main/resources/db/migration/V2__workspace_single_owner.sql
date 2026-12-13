-- V2: 每个工作区至多一个有效 OWNER
--
-- 目的：把 docs/TECHNICAL_DESIGN.md 6.2.1 的"唯一 OWNER"规则下沉到数据库，
-- 防止并发转让或绕过服务层写入造成两个 OWNER。
-- 说明：
--   * 只约束未软删除的成员行；工作区删除后成员被软删，不参与唯一性判断。
--   * workspaces.owner_id 与 OWNER 成员的一致性仍由应用层在同一事务中维护，
--     PostgreSQL 无法用普通约束表达跨表一致性。
--   * 若存量数据已存在多个 OWNER，本迁移会失败，这是有意的数据完整性检查，
--     需先人工核对再执行。

CREATE UNIQUE INDEX uk_workspace_single_owner
    ON workspace_members (workspace_id)
    WHERE role = 'OWNER' AND deleted_at IS NULL;
