-- 文档编辑乐观锁：两人同时编辑时避免后提交者静默覆盖
ALTER TABLE documents ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
