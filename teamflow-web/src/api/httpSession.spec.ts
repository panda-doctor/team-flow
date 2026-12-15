import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import axios, { type AxiosAdapter, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { http } from './http'
import { applySession, clearSession, getAccessToken } from './session'

const user = { id: 2, email: 'bob@example.com', displayName: 'Bob' }
const originalApiAdapter = http.defaults.adapter
const originalAxiosAdapter = axios.defaults.adapter

function response(config: InternalAxiosRequestConfig, data: unknown): AxiosResponse {
  return { data, status: 200, statusText: 'OK', headers: {}, config }
}

function unauthorized(config: InternalAxiosRequestConfig) {
  return Object.assign(new Error('Unauthorized'), {
    isAxiosError: true,
    config,
    response: { status: 401, statusText: 'Unauthorized', data: null, headers: {}, config },
  })
}

function adapter(handler: (config: InternalAxiosRequestConfig) => unknown): AxiosAdapter {
  return async (config) => handler(config) as never
}

describe('http + session coordinator', () => {
  beforeEach(() => {
    clearSession()
    applySession('token-1', user)
  })

  afterEach(() => {
    http.defaults.adapter = originalApiAdapter
    axios.defaults.adapter = originalAxiosAdapter
    clearSession()
  })

  it('refreshes once for three concurrent 401s and replays all requests', async () => {
    const seen = new Map<string, number>()
    http.defaults.adapter = adapter((config) => {
      const url = config.url ?? ''
      const attempt = (seen.get(url) ?? 0) + 1
      seen.set(url, attempt)
      if (attempt === 1) {
        throw unauthorized(config)
      }
      return response(config, { data: { ok: url } })
    })
    let refreshCalls = 0
    axios.defaults.adapter = adapter((config) => {
      if (config.url?.includes('/auth/csrf')) {
        return response(config, {})
      }
      if (config.url?.includes('/auth/refresh')) {
        refreshCalls++
        return response(config, { code: 'SUCCESS', data: { accessToken: 'token-2', expiresIn: 900, user } })
      }
      throw new Error(`unexpected raw request ${config.url}`)
    })

    const results = await Promise.all([
      http.get('/workspaces/a'),
      http.get('/workspaces/b'),
      http.get('/workspaces/c'),
    ])

    expect(results.map((item) => item.data.data.ok)).toEqual([
      '/workspaces/a', '/workspaces/b', '/workspaces/c',
    ])
    expect(refreshCalls).toBe(1)
    expect(getAccessToken()).toBe('token-2')
  })

  it('does not refresh login 401 responses', async () => {
    http.defaults.adapter = adapter((config) => {
      throw unauthorized(config)
    })
    let rawCalls = 0
    axios.defaults.adapter = adapter(() => {
      rawCalls++
      return response({} as InternalAxiosRequestConfig, {})
    })

    await expect(http.post('/auth/login', { email: 'bob@example.com', password: 'bad' }))
      .rejects.toBeDefined()
    expect(rawCalls).toBe(0)
    expect(getAccessToken()).toBe('token-1')
  })
})
