-- V4 中的 simple 全文索引从未被查询使用，移除以避免写放大与误解
DROP INDEX IF EXISTS idx_document_search_fts;
