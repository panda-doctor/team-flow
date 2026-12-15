/**
 * 统一 HTTP 客户端：自动注入 Access Token，401 时通过唯一会话协调器续期并重放一次请求。
 */
import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { API_BASE_URL, getAccessToken, refreshSession } from './session'

export const http = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  timeout: 15_000,
  headers: { 'Content-Type': 'application/json' },
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getAccessToken()
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
  }
  return config
})

interface RetriableConfig extends InternalAxiosRequestConfig {
  _retried?: boolean
}

function isAuthCredentialEndpoint(url: string | undefined): boolean {
  if (!url) {
    return false
  }
  return /\/auth\/(login|register|refresh|csrf)(?:\?|$)/.test(url)
}

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as RetriableConfig | undefined
    if (error.response?.status === 401 && config && !config._retried
      && !isAuthCredentialEndpoint(config.url)) {
      config._retried = true
      if (await refreshSession()) {
        return http.request(config)
      }
    }
    return Promise.reject(error)
  },
)
