# 性能基线报告（H05 隔离复核）

> 日期：2026-12-15｜脚本：`perf/k6/baseline.js`｜数据：`perf/seed.sql`｜规范结果：`perf/k6/result.json`｜原始摘要：`perf/k6/result-h05-raw.json`｜终端日志：`perf/k6/h05-run.txt`｜运行元数据：`perf/k6/h05-meta.json`

> 本报告取代 Day 35 初版性能结论。旧 `result.json` 中 `http_req_failed` 的阈值标记（`passes=0, fails=5867, thresholds.rate<0.01=false, value=0`）自相矛盾；原始文件保留为 `perf/k6/result-legacy-2026-12-14.json`，仅用于审计追溯，不作为通过证据。

## 1. 环境与数据集

| 项 | 值 |
|---|---|
| 客户端 | Windows 11，k6 v2.4.0（`commit/dd9395906d`，Go 1.26.11，windows/amd64） |
| 应用 | Spring Boot 单实例，`127.0.0.1:8081`，JDK 21，`SPRING_PROFILES_ACTIVE=dev`，`LOGGING_LEVEL_COM_TEAMFLOW=INFO`，当前整改工作树构建的 fat jar |
| 数据库 | 专用 `postgres:17` 容器 `teamflow-perf-pg`，`127.0.0.1:5433`，数据库 `perfdb_h05`，未调优默认参数 |
| 缓存 | 专用 `redis:7-alpine` 容器 `teamflow-perf-redis`，`127.0.0.1:6380` |
| 数据规模 | 5 个账号、1 个工作区、1 个项目、**10,000 条任务**（5 个状态各 2,000）、**10,000 篇文档**；压测结束后核对数量一致 |
| 数据生成 | `perf/seed.sql`（`generate_series`，执行后 `ANALYZE`） |
| 限流环境 | 基准运行显式将认证与搜索限流提高至 1,000/分钟，避免基准场景本身触发的 429 污染 API 性能结果；生产默认限流仍由独立功能测试覆盖 |

## 2. 压测配置

- 执行器：`constant-vus`，**20 VU**，**5 分钟**稳定窗口（`--env DURATION=5m`）。
- 账号轮换：5 个 perf 账号（OWNER + 4 MEMBER）；setup 阶段完成登录，5 分钟主循环不含登录/刷新。
- 思考时间：每轮 `sleep(1)`。
- 场景权重：任务列表 18%、看板 20%、文档列表 14%、文档搜索 20%、通知列表 10%、未读数 10%、任务更新 8%。
- 任务更新按 VU 分配独立任务并携带当前 `version`，版本冲突时重新读取，避免人为 409 污染结果。
- 预检：使用默认搜索限流 60/分钟的先导 5 分钟运行出现 1 次 `search 200` 失败（1 / 1,168 次搜索，失败率 0.017%，仍低于 1% 阈值）；原始结果保留为 `perf/k6/result-h05-precheck-raw.json`。正式基准提高搜索限流后复跑，0 失败。

## 3. 实测结果

| 指标 | 值 |
|---|---|
| 迭代数 | 5,892（19.52 iter/s） |
| HTTP 请求数 | 5,904（19.56 req/s） |
| 失败率 `http_req_failed` | **0.00%**（0 / 5,904，阈值 `<1%`） |
| 业务检查通过率 | 100%（5,892 / 5,892） |
| 平均响应 | 19.77 ms |
| P50 | 9.57 ms |
| P90 | 59.83 ms |
| **P95** | **62.66 ms** |
| P99 | 78.56 ms |
| 最大 | 339.87 ms |
| 网络 | 接收约 55 MB，发送约 2.6 MB |

k6 退出码为 0，终端 THRESHOLDS 显示 `✓ 'rate<0.01' rate=0.00%`。`result-h05-raw.json` 中 `http_req_failed.thresholds["rate<0.01"]` 被 k6 v2.4.0 的 summary-export 序列化为 `false`，这是该版本对 Rate 阈值布尔值的误报；`perf/k6/normalize-summary.mjs` 按 `metric.value` 与阈值表达式重算为 `true`，并把原始标记保留在 `normalization.recomputed[].rawSerialized` 中，规范结果见 `perf/k6/result.json`。原始摘要与终端日志均保留；摘要中的一次性 Access Token 已替换为 `<redacted>`。

未采集 CPU/内存与缓存命中率：本机未开启应用侧指标采集，本报告只声明 HTTP 与校验结果；不把目标值写成成果。

## 4. 查询计划（10,000 行数据，`EXPLAIN (ANALYZE, BUFFERS)`）

SQL 见 `perf/k6/h05-query-plan.sql`，workspace/project ID 为全新隔离库中的 1/1。

### 4.1 看板查询

```text
Limit  (actual time=2.751..2.763 rows=100 loops=1)
  ->  Sort  (Sort Key: "position", id; top-N heapsort; Memory: 32kB)
        ->  Seq Scan on tasks  (actual time=0.012..1.426 rows=10000 loops=1)
              Filter: ((deleted_at IS NULL) AND (workspace_id = 1) AND (project_id = 1))
Execution Time: 2.804 ms
```

### 4.2 搜索查询（`q=Release`，命中全部 10,000 篇的最坏情况）

```text
Limit  (actual time=27.096..27.101 rows=20 loops=1)
  ->  Sort  (Sort Key: similarity(title, 'Release') DESC, updated_at DESC, id DESC; top-N heapsort; Memory: 27kB)
        ->  Seq Scan on documents  (actual time=0.022..23.332 rows=10000 loops=1)
              Filter: ((deleted_at IS NULL) AND (workspace_id = 1)
                       AND (title ILIKE '%Release%' OR content_md ILIKE '%Release%'))
Execution Time: 27.137 ms
```

观察：当前数据量下规划器选择顺序扫描；搜索 `q=Release` 命中全部文档，trigram 索引没有选择度，属于最坏情况；看板全量查询使用顺序扫描 + top-N 排序。单条看板/搜索查询分别在 3 ms / 28 ms 量级，5 分钟混合场景 P95 为 62.66 ms。

## 5. 局限与后续

- 单主机、单实例、5 分钟窗口，虽使用独立数据库/Redis/后端进程，但不是生产容量规划或 SLA 承诺；未采集 JVM/GC、连接池、Redis 命中率与数据库等待事件。
- 认证登录/刷新未纳入 5 分钟混合循环；基准环境显式提高了认证与搜索限流，生产默认限流行为由专门的限流测试覆盖。
- 查询计划仍是 10k 规模下的最坏情况顺序扫描；后续数据增长时应按 `idx_task_board` / trigram 的选择性重新评估索引。
- 本报告是性能证据，不是功能门禁；功能门禁以 `docs/TESTING.md` 的单元、集成、E2E 结果为准。
- 本环境日志级别为 INFO，Day 35 初版未记录完整日志级别，两个版本的延迟数字不宜直接按差值解读。

## 6. 复现

```powershell
# 1. 独立 PostgreSQL 与 Redis（WSL Docker）
wsl -d redis -- docker run -d --rm --name teamflow-perf-pg `
  -e POSTGRES_USER=root -e POSTGRES_PASSWORD=123456 -e POSTGRES_DB=perfdb_h05 `
  -p 127.0.0.1:5433:5432 postgres:17
wsl -d redis -- docker run -d --rm --name teamflow-perf-redis `
  -p 127.0.0.1:6380:6379 redis:7-alpine redis-server --requirepass 123456

# 2. 使用当前构建的后端连接隔离环境（后台启动后等待 /actuator/health）
$env:SPRING_PROFILES_ACTIVE='dev'; $env:SERVER_PORT='8081'; $env:DB_NAME='perfdb_h05'
$env:DB_PORT='5433'; $env:DB_USERNAME='root'; $env:DB_PASSWORD='123456'
$env:REDIS_PORT='6380'; $env:REDIS_PASSWORD='123456'
$env:RATE_LIMIT_AUTH_REGISTER_PER_MINUTE='1000'; $env:RATE_LIMIT_AUTH_LOGIN_PER_MINUTE='1000'
$env:RATE_LIMIT_AUTH_REFRESH_PER_MINUTE='1000'; $env:RATE_LIMIT_SEARCH_PER_MINUTE='1000'
$env:LOGGING_LEVEL_COM_TEAMFLOW='INFO'
java -jar 'D:\Project\TeamFlow\teamflow-server\target\teamflow-server-0.1.0-SNAPSHOT.jar'

# 3. 准备数据
wsl -d redis -- bash -lc "docker exec -i teamflow-perf-pg psql -U root -d perfdb_h05 -v ON_ERROR_STOP=1 < /mnt/d/Project/TeamFlow/perf/seed.sql"

# 4. 执行并规范化结果
& 'D:\TestTools\k6\k6-v2.4.0-windows-amd64\k6.exe' run --no-color `
  --summary-export=perf/k6/result-h05-raw.json `
  --env BASE_URL=http://127.0.0.1:8081 --env VUS=20 --env DURATION=5m `
  perf/k6/baseline.js
node perf/k6/normalize-summary.mjs `
  perf/k6/result-h05-raw.json perf/k6/result.json perf/k6/h05-meta.json

# 5. 查询计划
wsl -d redis -- bash -lc "docker exec -i teamflow-perf-pg psql -U root -d perfdb_h05 < /mnt/d/Project/TeamFlow/perf/k6/h05-query-plan.sql"
```
