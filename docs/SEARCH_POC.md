# 中文搜索 POC 记录

> 日期：2026-12-14｜对应 Day 25｜实现见 `V4__document_search_indexes.sql` 与 `SearchService`

## 1. 方案

- 主查询：`title ILIKE '%q%' OR content_md ILIKE '%q%'`，按 `similarity(title, q)` 排序。
- 索引：`pg_trgm` GIN（title、content_md）；未使用的 FTS 表达式索引已由 V6 移除。
- 查询强制 `workspace_id = ? AND deleted_at IS NULL`；用户输入的 `%`、`_`、`\` 会被转义，避免扩大匹配范围。
- 列表和搜索结果只从数据库投影前 1200 字符再生成 160 字摘要，正文匹配仍在数据库侧完成，不把全文传给应用层。
- 明确不把 PostgreSQL `simple` 配置当作中文分词：当前能力是“部分匹配 + 相似度排序”，不是完整中文搜索。

## 2. 固定语料

| 编号 | 标题 | 正文 |
|---|---|---|
| D1 | 发布说明 Release Guide | `# 上线步骤` / 第一步：备份数据库 |
| D2 | 发布说明 v2 | 中文检索关键词：灰度发布与回滚 Release |
| D3 | （空正文） | — |

## 3. 命中结果（真实 PostgreSQL 17 + 应用 API）

| 查询 | 结果 | 说明 |
|---|---|---|
| `发布` | 命中 D1、D2 | 连续中文部分匹配 |
| `灰度` | 命中 D2 | 正文命中 |
| `Release` | 命中 D1、D2 | 英文/数字混合 |
| `第一步` | 命中 D1 | 正文长句片段 |
| 空字符串 | 400 `VALIDATION_ERROR` | 长度 1–100 |
| 101 字符 | 400 `VALIDATION_ERROR` | 上限校验 |
| `%` | 0 条 | 通配符被转义，不退化为全表匹配 |
| 跨工作区 | 不返回其他工作区文档 | 由 `workspace_id` 强制过滤 |

## 4. EXPLAIN 观察

开发库数据量极小（个位数文档）时，规划器选择 `idx_document_workspace` + Filter，未走 trigram GIN：

```text
Index Scan using idx_document_workspace on documents
  Index Cond: (workspace_id = 26)
  Filter: (deleted_at IS NULL AND (title ILIKE '%发布%' OR content_md ILIKE '%发布%'))
  Execution Time: 0.096 ms
```

结论：正确性已满足；GIN trigram 索引已创建，默认小数据量是否被选择取决于统计信息与选择度，当前不承诺固定执行计划。自动化集成用例在关闭顺序扫描后对 `content_md ILIKE` 条件验证计划出现 `trgm` 索引，用于证明索引可用；带 `workspace_id` 等值条件的应用查询在极小语料下仍可能选择 `idx_document_workspace` + Filter，不等同于真实大语料性能结论。

## 5. 已知限制

1. 当前不是中文分词，单字/两字查询在数据量大时可能退化为过滤扫描（仍返回正确结果，但不承诺 GIN 加速）。
2. 只按“包含”召回，不做同义词、拼音、繁简转换。
3. 排序以标题相似度为主，正文命中的权重未单独建模。
4. 结果按 `similarity(title)`、`updated_at`、`id` 稳定排序。
5. FTS 表达式索引已由 `V6__drop_unused_search_index.sql` 移除；列表/搜索接口不返回正文，只返回摘要。

## 6. 决策

保留 PostgreSQL 方案（`pg_trgm` + ILIKE），不引入 zhparser/Meilisearch；若后续需要完整中文分词或更高召回，必须按 ADR 流程评审外部搜索服务。详见 ADR-017。
