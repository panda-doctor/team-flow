/** 通知状态：未读数、分页列表与已读操作。 */
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import {
  getUnreadCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  type Notification,
} from '@/api/notifications'

export const useNotificationStore = defineStore('notifications', () => {
  const pageSize = 30
  const items = ref<Notification[]>([])
  const unread = ref(0)
  const loading = ref(false)
  const loadingMore = ref(false)
  const total = ref(0)
  const page = ref(0)
  const hasMore = computed(() => items.value.length < total.value)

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
      const result = await listNotifications(0, pageSize)
      items.value = result.items
      total.value = result.total
      page.value = 0
      await refreshUnread()
    } finally {
      loading.value = false
    }
  }

  async function loadMore(): Promise<void> {
    if (loadingMore.value || !hasMore.value) {
      return
    }
    loadingMore.value = true
    try {
      const result = await listNotifications(page.value + 1, pageSize)
      const existing = new Set(items.value.map((item) => item.id))
      items.value = [...items.value, ...result.items.filter((item) => !existing.has(item.id))]
      total.value = result.total
      page.value += 1
    } finally {
      loadingMore.value = false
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
    total.value = 0
    page.value = 0
    loadingMore.value = false
  }

  return {
    items,
    unread,
    loading,
    loadingMore,
    total,
    hasMore,
    load,
    loadMore,
    refreshUnread,
    markRead,
    markAll,
    clear,
  }
})
