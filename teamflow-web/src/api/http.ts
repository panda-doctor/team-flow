/**
 * 统一 HTTP 客户端：自动注入 Access Token，401 时用 Refresh Cookie 续期并重放一次请求。
 * Access Token 只保存在内存，页面刷新后由 stores/auth 的 bootstrap 重新换取。
 */
import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import type { ApiEnvelope } from './types'

let accessToken: string | null = null

/** Access Token 只保存在内存，不写入 localStorage / sessionStorage。 */
export function setAccessToken(token: string | null): void {
  accessToken = token
}

const baseURL = import.meta.env.VITE_API_BASE_URL ?? '/api'

export const http = axios.create({
  baseURL,
  withCredentials: true,
  timeout: 15_000,
  headers: { 'Content-Type': 'application/json' },
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  if (accessToken) {
    config.headers.set('Authorization', `Bearer ${accessToken}`)
  }
  return config
})

interface RetriableConfig extends InternalAxiosRequestConfig {
  _retried?: boolean
}

let refreshing: Promise<boolean> | null = null

async function refreshSession(): Promise<boolean> {
  try {
    const { data } = await axios.post<ApiEnvelope<{ accessToken: string }>>(
      `${baseURL}/auth/refresh`,
      {},
      { withCredentials: true },
    )
    setAccessToken(data.data.accessToken)
    return true
  } catch {
    setAccessToken(null)
    return false
  }
}

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as RetriableConfig | undefined
    if (error.response?.status === 401 && config && !config._retried) {
      config._retried = true
      refreshing ??= refreshSession().finally(() => {
        refreshing = null
      })
      if (await refreshing) {
        return http.request(config)
      }
    }
    return Promise.reject(error)
  },
)
