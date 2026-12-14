# 性能基线报告（Day 35）

> 日期：2026-12-14｜脚本：`perf/k6/baseline.js`｜数据：`perf/seed.sql`｜原始结果：`perf/k6/result.json`

## 1. 环境与数据集

| 项 | 值 |
|---|---|
| 客户端 | Windows 11，k6 v2.4.0（`D:\TestTools\k6`） |
| 应用 | Spring Boot 单实例，本地 `127.0.0.1:8080`，JDK 21 |
| 数据库/缓存 | PostgreSQL 17 与 Redis 7（WSL2 Docker 容器，未调优默认参数） |
| 数据规模 | 5 个账号、1 个工作区、1 个项目、**10,000 条任务**（5 个状态各 2,000）、**10,000 篇文档** |
| 数据生成 | `perf/seed.sql`（`generate_series`，执行后 `ANALYZE`） |

## 2. 压测配置

- 执行器：`constant-vus`，**20 VU**，**5 分钟**稳定窗口（`--env DURATION=5m`）。
- 账号轮换：5 个 perf 账号（OWNER + 4 MEMBER），规避搜索 60 次/分钟/用户的限流。
- 思考时间：每轮 `sleep(1)`。
- 场景权重：任务列表 18%、看板 20%、文档列表 14%、文档搜索 20%、通知列表 10%、未读数 10%、任务更新 8%。
- 任务更新按 VU 分配独立任务并携带当前 `version`，版本冲突时重新读取，避免人为 409 污染结果。

## 3. 实测结果

| 指标 | 值 |
|---|---|
| 迭代数 | 5,855（19.39 iter/s） |
| HTTP 请求数 | 5,867（19.43 req/s） |
| 失败率 `http_req_failed` | **0.00%**（0 / 5,867，阈值 `<1%`） |
| 业务检查通过率 | 100%（5,855 / 5,855） |
| 平均响应 | 26.01 ms |
| P50 | 16.05 ms |
| P90 | 70.17 ms |
| **P95** | **82.84 ms** |
| P99 | 106.13 ms |
| 最大 | 298.24 ms |
| 网络 | 接收约 55 MB，发送约 2.3 MB |

未采集 CPU/内存与缓存命中率：本地未开启应用侧指标采集，本报告只声明 HTTP 与校验结果；不把目标值写成成果。

## 4. 查询计划（10,000 行数据，`EXPLAIN (ANALYZE, BUFFERS)`）

### 4.1 看板查询

```text
Limit (actual time=3.285..3.297 rows=100)
 -> Sort (Sort Key: position, id; top-N heapsort; Memory: 37kB)
    -> Seq Scan on tasks (actual time=0.035..1.484 rows=10000)
       Filter: deleted_at IS NULL AND workspace_id=40 AND project_id=29
       Rows Removed by Filter: 39
 Execution Time: 3.328 ms
```

### 4.2 搜索查询（`q=Release`，命中全部 10,000 篇的最坏情况）

```text
Limit (actual time=29.582..29.586 rows=20)
 -> Sort (Sort Key: similarity(title,'Release') DESC, updated_at DESC, id DESC; top-N heapsort)
    -> Seq Scan on documents (actual time=0.020..23.541 rows=10000)
       Filter: deleted_at IS NULL AND workspace_id=40 AND (title ILIKE '%Release%' OR content_md ILIKE '%Release%')
       Rows Removed by Filter: 21
 Execution Time: 29.629 ms
```

### 4.3 观察

1. 当前数据量下规划器选择顺序扫描；搜索 `q=Release` 命中全部文档，trigram 索引没有选择度可用，属于最坏情况。
2. 看板全量查询（不带 status）缺少 `(workspace_id, project_id, position, id)` 的过滤+排序组合索引，`idx_task_board` 以 status 为第三列，本次使用顺序扫描 + top-N 排序；10k 规模 3.3 ms 可接受，后续数据量增长时建议补充。
3. 单条看板/搜索请求均在 30 ms 内，k6 5 分钟混合场景 P95 约 82.84 ms，未发现错误或超时。

## 5. 局限与后续

- 仅 5 分钟、单实例、单机容器，不是容量规划结论；未隔离 Postgres/Redis 与应用争抢 CPU 的影响。
- 登录/刷新未纳入混合场景：认证接口按 IP 限流（登录 10 次/分钟），持续压测会主要测到 429；如需覆盖应改用独立限流窗口或测试专用配置。
- 未采集应用 JVM/GC、连接池、Redis 命中率与数据库等待事件；后续可接 Prometheus 后补充。
- 结论：在“10k 任务 + 10k 文档、20 VU、5 分钟混合读写”的本机基线中，无错误、P95 82.84 ms；该结果不作为生产 SLA 承诺。

## 6. 复现

```powershell
# 1. 初始化数据（本地 devdb，重复执行不会重复插入）
wsl -d redis -- bash -lc "docker exec -i pg17 psql -U root -d devdb < /mnt/d/Project/TeamFlow/perf/seed.sql"

# 2. 启动后端（本地容器账号）后运行
& "D:\TestTools\k6\k6-v2.4.0-windows-amd64\k6.exe" run `
  --summary-export=perf/k6/result.json --env VUS=20 --env DURATION=5m perf/k6/baseline.js
```
