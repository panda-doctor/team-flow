-- 项目负责人语义固定为创建者：MVP 不提供项目 owner 变更接口/UI。
-- 先校正历史上可能为空或不一致的 owner_id，再建立非空、用户外键与不可变约束。
UPDATE projects
SET owner_id = created_by
WHERE owner_id IS NULL OR owner_id <> created_by;

ALTER TABLE projects ALTER COLUMN owner_id SET NOT NULL;
ALTER TABLE projects ADD CONSTRAINT fk_project_owner FOREIGN KEY (owner_id) REFERENCES users (id);
ALTER TABLE projects ADD CONSTRAINT ck_project_owner_creator CHECK (owner_id = created_by);
