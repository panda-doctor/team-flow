/** 通知接口，契约见 docs/API.md 第 8 节。 */
import { http } from './http'
import type { ApiEnvelope, PageData } from './types'

export interface Notification {
  id: number
  workspaceId: number
  type: string
  payload: Record<string, unknown>
  readAt: string | null
  createdAt: string
}

export async function listNotifications(page = 0, size = 20): Promise<PageData<Notification>> {
  const response = await http.get<ApiEnvelope<PageData<Notification>>>('/notifications', {
    params: { page, size },
  })
  return response.data.data
}

export async function getUnreadCount(): Promise<number> {
  const response = await http.get<ApiEnvelope<{ count: number }>>('/notifications/unread-count')
  return response.data.data.count
}

export async function markNotificationRead(notificationId: number): Promise<void> {
  await http.patch(`/notifications/${notificationId}/read`)
}

export async function markAllNotificationsRead(): Promise<void> {
  await http.patch('/notifications/read-all')
}
