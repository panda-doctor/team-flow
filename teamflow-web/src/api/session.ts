/**
 * 会话状态与刷新协调器：Access Token 的唯一存放点。
 * 登录/刷新写入会话，401 刷新失败或显式清除时广播会话变化。
 */
import axios from 'axios'
import type { ApiEnvelope, AuthResponse, CurrentUser } from './types'

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api'

export interface AuthSession {
  token: string
  user: CurrentUser
}

type SessionListener = (session: AuthSession | null) => void
type ExpiredListener = () => void

let current: AuthSession | null = null
let refreshInFlight: Promise<AuthSession | null> | null = null
const listeners = new Set<SessionListener>()
const expiredListeners = new Set<ExpiredListener>()

export function getSession(): AuthSession | null {
  return current
}

export function getAccessToken(): string | null {
  return current?.token ?? null
}

export function subscribeSession(listener: SessionListener): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function onSessionExpired(listener: ExpiredListener): () => void {
  expiredListeners.add(listener)
  return () => expiredListeners.delete(listener)
}

export function applySession(token: string, user: CurrentUser): void {
  current = { token, user }
  listeners.forEach((listener) => listener(current))
}

export function clearSession(): void {
  if (current === null) {
    return
  }
  current = null
  listeners.forEach((listener) => listener(null))
}

async function requestRefresh(): Promise<AuthSession | null> {
  try {
    // CSRF Cookie 由该接口刷新；Refresh 依赖 Cookie，必须带 X-XSRF-TOKEN。
    await axios.get(`${API_BASE_URL}/auth/csrf`, { withCredentials: true, withXSRFToken: true })
    const { data } = await axios.post<ApiEnvelope<AuthResponse>>(
      `${API_BASE_URL}/auth/refresh`,
      {},
      { withCredentials: true, withXSRFToken: true },
    )
    applySession(data.data.accessToken, data.data.user)
    return getSession()
  } catch {
    clearSession()
    expiredListeners.forEach((listener) => listener())
    return null
  }
}

/**
 * 单飞刷新：并发请求共享同一次 CSRF 获取与 Refresh，避免后端把并发消费当作重放。
 * 返回 null 表示会话已失效，并已通知订阅者。
 */
export function refreshSession(): Promise<AuthSession | null> {
  if (refreshInFlight === null) {
    refreshInFlight = requestRefresh().finally(() => {
      refreshInFlight = null
    })
  }
  return refreshInFlight
}
