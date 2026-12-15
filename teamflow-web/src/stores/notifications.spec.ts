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

const defaultPage = {
  items: [
    { id: 1, workspaceId: 1, type: 'COMMENT_ADDED', payload: { message: 'new' }, readAt: null, createdAt: '' },
    { id: 2, workspaceId: 1, type: 'TASK_ASSIGNED', payload: { message: 'read' }, readAt: '2026-12-14', createdAt: '' },
  ],
  page: 0,
  size: 30,
  total: 2,
  totalPages: 1,
}

describe('notification store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.mocked(listNotifications).mockReset()
    vi.mocked(listNotifications).mockResolvedValue(defaultPage)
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

  it('loads additional pages, deduplicates ids and stops at total', async () => {
    const store = useNotificationStore()
    const third = {
      id: 3,
      workspaceId: 1,
      type: 'INVITATION_ACCEPTED',
      payload: { message: 'third' },
      readAt: null,
      createdAt: '',
    }
    vi.mocked(listNotifications)
      .mockResolvedValueOnce({ ...defaultPage, items: defaultPage.items.slice(0, 2), total: 3 })
      .mockResolvedValueOnce({
        ...defaultPage,
        items: [defaultPage.items[1]!, third],
        page: 1,
        total: 3,
      })

    await store.load()
    expect(store.hasMore).toBe(true)
    await store.loadMore()
    expect(store.items.map((item) => item.id)).toEqual([1, 2, 3])
    expect(store.hasMore).toBe(false)
    expect(listNotifications).toHaveBeenLastCalledWith(1, 30)

    await store.loadMore()
    expect(listNotifications).toHaveBeenCalledTimes(2)
  })
})
