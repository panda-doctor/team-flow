/** 通知状态：未读数、列表与已读操作；实时事件到达时只刷新未读数。 */
import { defineStore } from 'pinia'
import { ref } from 'vue'
import {
  getUnreadCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  type Notification,
} from '@/api/notifications'

export const useNotificationStore = defineStore('notifications', () => {
  const items = ref<Notification[]>([])
  const unread = ref(0)
  const loading = ref(false)

  async function refreshUnread(): Promise<void> {
    try {
      unread.value = await getUnreadCount()
    } catch {
      // 未登录或网络异常时保持原值
    }
  }

  async function load(): Promise<void> {
    loading.value = true
    try {
      const page = await listNotifications(0, 30)
      items.value = page.items
      unread.value = page.items.filter((item) => item.readAt === null).length
      await refreshUnread()
    } finally {
      loading.value = false
    }
  }

  async function markRead(id: number): Promise<void> {
    await markNotificationRead(id)
    await load()
  }

  async function markAll(): Promise<void> {
    await markAllNotificationsRead()
    await load()
  }

  function clear(): void {
    items.value = []
    unread.value = 0
  }

  return { items, unread, loading, load, refreshUnread, markRead, markAll, clear }
})
