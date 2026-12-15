/* global process, console */
// k6 v2.4.0 的 --summary-export 会把 Rate 类指标（如 http_req_failed）的阈值布尔值写成误报。
// 本脚本保留原始 summary，仅依据 metric.value 与阈值表达式重算并记录阈值结果；k6 退出码与终端 THRESHOLDS 仍是执行事实。
import { readFileSync, writeFileSync } from 'node:fs'

const [input, output, metaInput] = process.argv.slice(2)
if (!input || !output) {
  console.error('usage: node normalize-summary.mjs <raw-summary.json> <result.json> [run-meta.json]')
  process.exit(1)
}

const raw = JSON.parse(readFileSync(input, 'utf8'))
const recomputed = []
const operators = {
  '<': (value, limit) => value < limit,
  '<=': (value, limit) => value <= limit,
  '>': (value, limit) => value > limit,
  '>=': (value, limit) => value >= limit,
  '==': (value, limit) => value === limit,
  '!=': (value, limit) => value !== limit,
}

for (const [metricName, metric] of Object.entries(raw.metrics ?? {})) {
  if (!metric || typeof metric !== 'object' || !metric.thresholds) {
    continue
  }
  for (const [expression, rawFlag] of Object.entries(metric.thresholds)) {
    const match = /^rate\s*(<=|>=|==|!=|<|>)\s*([0-9.]+)$/.exec(expression)
    if (!match) {
      throw new Error(`unsupported threshold expression for ${metricName}: ${expression}`)
    }
    const limit = Number(match[2])
    const value = Number(metric.value)
    if (!Number.isFinite(value) || !Number.isFinite(limit)) {
      throw new Error(`invalid threshold value for ${metricName}`)
    }
    const computed = operators[match[1]](value, limit)
    metric.thresholds[expression] = computed
    recomputed.push({
      metric: metricName,
      threshold: expression,
      value,
      limit,
      rawSerialized: rawFlag,
      recomputed: computed,
    })
  }
}

raw.normalization = {
  source: input,
  tool: 'perf/k6/normalize-summary.mjs',
  reason: 'k6 v2.4.0 summary-export serializes Rate metric threshold booleans incorrectly; threshold flags recomputed from metric.value and expressions. k6 exit code and terminal THRESHOLDS section remain authoritative.',
  recomputed,
}

if (Array.isArray(raw.setup_data?.tokens)) {
  raw.setup_data.tokens = raw.setup_data.tokens.map((item) => ({
    ...item,
    token: '<redacted>',
  }))
}

if (metaInput) {
  raw.run = JSON.parse(readFileSync(metaInput, 'utf8'))
}
writeFileSync(output, `${JSON.stringify(raw, null, 4)}\n`, 'utf8')
console.log(`Normalized ${recomputed.length} threshold flag(s) into ${output}`)
