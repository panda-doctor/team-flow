import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('@/api/notifications', () => ({
  getUnreadCount: vi.fn(async () => 2),
  listNotifications: vi.fn(async () => ({
    items: [
      { id: 1, workspaceId: 1, type: 'COMMENT_ADDED', payload: { message: 'new' }, readAt: null, createdAt: '' },
      { id: 2, workspaceId: 1, type: 'TASK_ASSIGNED', payload: { message: 'read' }, readAt: '2026-12-14', createdAt: '' },
    ],
    page: 0,
    size: 30,
    total: 2,
    totalPages: 1,
  })),
  markNotificationRead: vi.fn(async () => undefined),
  markAllNotificationsRead: vi.fn(async () => undefined),
}))

import { getUnreadCount, listNotifications, markAllNotificationsRead, markNotificationRead } from '@/api/notifications'
import { useNotificationStore } from '@/stores/notifications'

describe('notification store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.mocked(listNotifications).mockClear()
    vi.mocked(getUnreadCount).mockClear()
    vi.mocked(markNotificationRead).mockClear()
    vi.mocked(markAllNotificationsRead).mockClear()
  })

  it('refreshes unread count without loading list', async () => {
    const store = useNotificationStore()
    await store.refreshUnread()

    expect(store.unread).toBe(2)
    expect(store.items).toHaveLength(0)
    expect(listNotifications).not.toHaveBeenCalled()
  })

  it('loads items and keeps unread count from server', async () => {
    const store = useNotificationStore()
    await store.load()

    expect(store.items).toHaveLength(2)
    expect(store.unread).toBe(2)
    expect(store.loading).toBe(false)
  })

  it('marks one/all as read and clears state', async () => {
    const store = useNotificationStore()
    await store.load()

    await store.markRead(1)
    expect(markNotificationRead).toHaveBeenCalledWith(1)
    expect(listNotifications).toHaveBeenCalledTimes(2)

    await store.markAll()
    expect(markAllNotificationsRead).toHaveBeenCalled()

    store.clear()
    expect(store.items).toHaveLength(0)
    expect(store.unread).toBe(0)
  })
})
