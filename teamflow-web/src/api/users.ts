/** 当前用户资料与登录会话 API 封装，路径对齐 docs/API.md 第 2 节。 */
import { http } from './http'
import type { ApiEnvelope, CurrentUser } from './types'

export interface LoginSession {
  id: number
  userAgent: string | null
  ipAddress: string | null
  createdAt: string
  lastUsedAt: string | null
}

export async function getMe(): Promise<CurrentUser> {
  const response = await http.get<ApiEnvelope<CurrentUser>>('/users/me')
  return response.data.data
}

export async function updateProfile(payload: { displayName: string }): Promise<CurrentUser> {
  const response = await http.patch<ApiEnvelope<CurrentUser>>('/users/me', payload)
  return response.data.data
}

export async function listSessions(): Promise<LoginSession[]> {
  const response = await http.get<ApiEnvelope<LoginSession[]>>('/users/sessions')
  return response.data.data
}

export async function revokeSession(sessionId: number): Promise<void> {
  await http.delete(`/users/sessions/${sessionId}`)
}
