import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AxiosAdapter, AxiosResponse, InternalAxiosRequestConfig } from 'axios'

const sessionMock = vi.hoisted(() => ({
  API_BASE_URL: '/api',
  getAccessToken: vi.fn<() => string | null>(() => 'token-1'),
  refreshSession: vi.fn(),
}))

vi.mock('./session', () => sessionMock)

import { http } from './http'

function unauthorized(config: InternalAxiosRequestConfig) {
  return Object.assign(new Error('Unauthorized'), {
    isAxiosError: true,
    config,
    response: { status: 401, statusText: 'Unauthorized', data: null, headers: {}, config },
  })
}

function adapter(handler: (config: InternalAxiosRequestConfig) => AxiosResponse | Promise<AxiosResponse>): AxiosAdapter {
  return async (config) => handler(config)
}

describe('http auth interception', () => {
  beforeEach(() => {
    sessionMock.getAccessToken.mockReturnValue('token-1')
    sessionMock.refreshSession.mockReset()
  })

  it('refreshes once on 401 and retries the request', async () => {
    let calls = 0
    http.defaults.adapter = adapter((config) => {
      calls++
      if (calls === 1) {
        throw unauthorized(config)
      }
      return { data: { data: { ok: true } }, status: 200, statusText: 'OK', headers: {}, config }
    })
    sessionMock.refreshSession.mockResolvedValue({ token: 'token-2', user: { id: 2 } })

    const response = await http.get('/workspaces')

    expect(response.data.data.ok).toBe(true)
    expect(calls).toBe(2)
    expect(sessionMock.refreshSession).toHaveBeenCalledTimes(1)
  })

  it('does not refresh credentials endpoints', async () => {
    http.defaults.adapter = adapter((config) => {
      throw unauthorized(config)
    })

    await expect(http.post('/auth/login', { email: 'a@example.com', password: 'bad' }))
      .rejects.toBeDefined()
    expect(sessionMock.refreshSession).not.toHaveBeenCalled()
  })

  it('does not retry when refresh fails', async () => {
    let calls = 0
    http.defaults.adapter = adapter((config) => {
      calls++
      throw unauthorized(config)
    })
    sessionMock.refreshSession.mockResolvedValue(null)

    await expect(http.get('/workspaces')).rejects.toBeDefined()
    expect(calls).toBe(1)
    expect(sessionMock.refreshSession).toHaveBeenCalledTimes(1)
  })
})
