import { describe, expect, it } from 'vitest'
import { apiErrorMessage, toApiError } from './errors'

function responseError(status: number, data: unknown, headers: Record<string, string> = {}) {
  return { isAxiosError: true, response: { status, data, headers } }
}

describe('api error mapping', () => {
  it('uses backend message, business code and trace id', () => {
    const info = toApiError(responseError(409, {
      code: 'OPTIMISTIC_LOCK_CONFLICT',
      message: '数据已被修改',
      traceId: 'trace-1',
    }))

    expect(info).toMatchObject({
      status: 409,
      code: 'OPTIMISTIC_LOCK_CONFLICT',
      message: '数据已被修改',
      traceId: 'trace-1',
    })
  })

  it('adds Retry-After seconds for 429 responses', () => {
    const error = responseError(429, { code: 'RATE_LIMITED', message: '请求过于频繁' }, { 'retry-after': '30' })

    expect(apiErrorMessage(error)).toBe('请求过于频繁（30 秒后可重试）')
  })

  it('falls back for network failures without a response', () => {
    const info = toApiError({ isAxiosError: true, message: 'Network Error' })

    expect(info.status).toBe(0)
    expect(apiErrorMessage({ isAxiosError: true })).toContain('网络连接失败')
  })
})
