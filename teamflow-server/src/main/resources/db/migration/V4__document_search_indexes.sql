-- 文档检索：pg_trgm 支持中英文部分匹配，simple 全文索引作为辅助
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_document_title_trgm
  ON documents USING gin (title gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_document_content_trgm
  ON documents USING gin (content_md gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_document_search_fts
  ON documents USING gin (to_tsvector('simple', title || ' ' || content_md));
