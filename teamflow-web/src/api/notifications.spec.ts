import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./http', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}))

import { http } from './http'
import {
  getUnreadCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from './notifications'

describe('notifications api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
    vi.mocked(http.patch).mockReset()
  })

  it('loads paged notifications and unread count', async () => {
    vi.mocked(http.get).mockResolvedValueOnce({
      data: { data: { items: [], page: 1, size: 20, total: 0, totalPages: 0 } },
    }).mockResolvedValueOnce({ data: { data: { count: 3 } } })

    await listNotifications(1, 20)
    await getUnreadCount()

    expect(http.get).toHaveBeenNthCalledWith(1, '/notifications', { params: { page: 1, size: 20 } })
    expect(http.get).toHaveBeenNthCalledWith(2, '/notifications/unread-count')
  })

  it('marks one or all notifications read', async () => {
    vi.mocked(http.patch).mockResolvedValue({ data: null })

    await markNotificationRead(5)
    await markAllNotificationsRead()

    expect(http.patch).toHaveBeenNthCalledWith(1, '/notifications/5/read')
    expect(http.patch).toHaveBeenNthCalledWith(2, '/notifications/read-all')
  })
})
