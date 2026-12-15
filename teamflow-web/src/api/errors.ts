/** 统一解析后端错误信封、HTTP 状态与 Retry-After，供页面展示一致的错误信息。 */
import axios from 'axios'
import type { ApiEnvelope } from './types'

export interface ApiErrorInfo {
  status: number
  code: string
  message: string
  retryAfter?: number
  traceId?: string
}

export function toApiError(error: unknown): ApiErrorInfo {
  if (!axios.isAxiosError(error)) {
    return {
      status: 0,
      code: 'UNKNOWN',
      message: error instanceof Error && error.message ? error.message : '请求失败',
    }
  }
  const status = error.response?.status ?? 0
  const body = error.response?.data
  const envelope = body && typeof body === 'object' ? body as Partial<ApiEnvelope<unknown>> : undefined
  const code = typeof envelope?.code === 'string' && envelope.code
    ? envelope.code
    : status > 0 ? `HTTP_${status}` : 'NETWORK_ERROR'
  const message = typeof envelope?.message === 'string' && envelope.message
    ? envelope.message
    : status > 0 ? `请求失败（HTTP ${status}）` : '网络连接失败，请检查网络后重试'
  const header = error.response?.headers?.['retry-after'] ?? error.response?.headers?.['Retry-After']
  const retryAfter = parseRetryAfter(header)
  return {
    status,
    code,
    message,
    retryAfter,
    traceId: typeof envelope?.traceId === 'string' ? envelope.traceId : undefined,
  }
}

export function apiErrorMessage(error: unknown, fallback = '请求失败'): string {
  const info = toApiError(error)
  const message = info.message || fallback
  return info.status === 429 && info.retryAfter
    ? `${message}（${info.retryAfter} 秒后可重试）`
    : message
}

function parseRetryAfter(header: unknown): number | undefined {
  const raw = Array.isArray(header) ? header[0] : header
  if (typeof raw === 'number' && Number.isFinite(raw) && raw >= 0) {
    return Math.ceil(raw)
  }
  if (typeof raw !== 'string') {
    return undefined
  }
  const seconds = Number(raw)
  if (Number.isFinite(seconds) && seconds >= 0) {
    return Math.ceil(seconds)
  }
  const date = Date.parse(raw)
  if (!Number.isNaN(date)) {
    return Math.max(0, Math.ceil((date - Date.now()) / 1000))
  }
  return undefined
}
