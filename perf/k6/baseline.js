// k6 混合场景：任务列表/看板、文档列表/搜索、通知、任务更新
// 运行：k6 run --summary-export=perf/k6/result-h05-raw.json perf/k6/baseline.js
// 随后执行 node perf/k6/normalize-summary.mjs perf/k6/result-h05-raw.json perf/k6/result.json perf/k6/h05-meta.json
// 环境变量：BASE_URL（默认 http://127.0.0.1:8080）、VUS（默认 20）、DURATION（默认 60s）
import http from 'k6/http'
import { check, sleep } from 'k6'

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8080'
const EMAILS = [
  'perf-owner@teamflow.local',
  'perf-m1@teamflow.local',
  'perf-m2@teamflow.local',
  'perf-m3@teamflow.local',
  'perf-m4@teamflow.local',
]

export const options = {
  scenarios: {
    mixed: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 20),
      duration: __ENV.DURATION || '60s',
    },
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  thresholds: {
    // 失败率护栏：错误率必须低于 1%；性能目标按实际结果报告，不预置通过线
    http_req_failed: ['rate<0.01'],
  },
}

export function setup() {
  const tokens = []
  for (const email of EMAILS) {
    const login = http.post(
      `${BASE}/api/auth/login`,
      JSON.stringify({ email, password: 'Password123' }),
      { headers: { 'Content-Type': 'application/json' } },
    )
    if (login.status !== 200) {
      throw new Error(`login failed for ${email}: ${login.status} ${login.body}`)
    }
    const token = login.json('data.accessToken')
    const workspaces = http.get(`${BASE}/api/workspaces`, {
      headers: { Authorization: `Bearer ${token}` },
    })
    const workspace = workspaces.json('data').find((item) => item.name === 'perf-teamflow')
    if (!workspace) {
      throw new Error(`perf workspace not found for ${email}`)
    }
    tokens.push({ token, workspaceId: workspace.id })
  }

  const owner = tokens[0]
  const projects = http.get(`${BASE}/api/workspaces/${owner.workspaceId}/projects?page=0&size=100`, {
    headers: { Authorization: `Bearer ${owner.token}` },
  })
  const project = projects.json('data').items.find((item) => item.name === 'perf-project')
  if (!project) {
    throw new Error('perf project not found')
  }
  const tasks = http.get(
    `${BASE}/api/workspaces/${owner.workspaceId}/projects/${project.id}/tasks?page=0&size=30&sort=position,asc`,
    { headers: { Authorization: `Bearer ${owner.token}` } },
  )
  const taskItems = tasks.json('data').items
  return {
    tokens,
    workspaceId: owner.workspaceId,
    projectId: project.id,
    tasks: taskItems.slice(0, 30).map((task) => ({ id: task.id, version: task.version })),
  }
}

export default function (data) {
  const user = data.tokens[(__VU + __ITER) % data.tokens.length]
  const headers = { headers: { Authorization: `Bearer ${user.token}` } }
  const ws = user.workspaceId
  const pick = Math.random()

  if (pick < 0.18) {
    const response = http.get(`${BASE}/api/workspaces/${ws}/projects/${data.projectId}/tasks?page=0&size=20`, headers)
    check(response, { 'task list 200': (r) => r.status === 200 })
  } else if (pick < 0.38) {
    const response = http.get(
      `${BASE}/api/workspaces/${ws}/projects/${data.projectId}/tasks?page=0&size=100&sort=position,asc`,
      headers,
    )
    check(response, { 'board 200': (r) => r.status === 200 })
  } else if (pick < 0.52) {
    const response = http.get(`${BASE}/api/workspaces/${ws}/documents?page=0&size=20`, headers)
    check(response, { 'documents list 200': (r) => r.status === 200 })
  } else if (pick < 0.72) {
    const response = http.get(
      `${BASE}/api/workspaces/${ws}/documents/search?q=Release&page=0&size=20`,
      headers,
    )
    check(response, { 'search 200': (r) => r.status === 200 })
  } else if (pick < 0.82) {
    const response = http.get(`${BASE}/api/notifications?page=0&size=20`, headers)
    check(response, { 'notifications 200': (r) => r.status === 200 })
  } else if (pick < 0.92) {
    const response = http.get(`${BASE}/api/notifications/unread-count`, headers)
    check(response, { 'unread count 200': (r) => r.status === 200 })
  } else {
    // 每个 VU 使用自己的任务，避免版本冲突导致人为 409
    const slot = (__VU - 1) % data.tasks.length
    const task = data.tasks[slot]
    const response = http.put(
      `${BASE}/api/workspaces/${ws}/tasks/${task.id}`,
      JSON.stringify({ title: `Perf Task ${task.id}`, priority: 'MEDIUM', version: task.version }),
      { ...headers, headers: { ...headers.headers, 'Content-Type': 'application/json' } },
    )
    check(response, { 'task update 200': (r) => r.status === 200 })
    if (response.status === 200) {
      task.version = response.json('data.version')
    } else if (response.status === 409) {
      const detail = http.get(`${BASE}/api/workspaces/${ws}/tasks/${task.id}`, headers)
      if (detail.status === 200) {
        task.version = detail.json('data.version')
      }
    }
  }
  sleep(1)
}
