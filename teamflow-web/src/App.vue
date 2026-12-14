<script setup lang="ts">
// 应用外壳：固定顶栏（工作区切换、实时状态、通知）+ 路由出口。
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'
import { useNotificationStore } from '@/stores/notifications'
import type { Notification } from '@/api/notifications'
import {
  connectRealtime,
  disconnectRealtime,
  onNotificationEvent,
  onRealtimeStatus,
  setRealtimeWorkspace,
  type RealtimeStatus,
} from '@/realtime/stomp'

const auth = useAuthStore()
const workspaceStore = useWorkspaceStore()
const notifications = useNotificationStore()
const router = useRouter()

const realtimeStatus = ref<RealtimeStatus>('idle')
const notificationVisible = ref(false)

const statusLabel = computed(() => {
  switch (realtimeStatus.value) {
    case 'connected':
      return '实时已连接'
    case 'connecting':
      return '连接中'
    case 'reconnecting':
      return '重连中'
    case 'error':
      return '连接异常'
    default:
      return ''
  }
})

const statusType = computed(() => {
  if (realtimeStatus.value === 'connected') {
    return 'success'
  }
  return realtimeStatus.value === 'error' ? 'danger' : 'warning'
})

// 登录状态变化时同步工作区上下文：登录后加载列表，登出后清空
watch(
  () => auth.isAuthenticated,
  async (authenticated) => {
    if (authenticated) {
      try {
        await workspaceStore.load()
      } catch {
        // 列表页会给出具体错误提示
      }
      await notifications.refreshUnread()
    } else {
      workspaceStore.clear()
      notifications.clear()
    }
  },
  { immediate: true },
)

watch(
  () => auth.accessToken,
  (token) => {
    if (token) {
      connectRealtime(token, workspaceStore.currentId, () => {
        void auth.refreshSession()
      })
    } else {
      disconnectRealtime()
    }
  },
  { immediate: true },
)

watch(
  () => workspaceStore.currentId,
  (workspaceId) => setRealtimeWorkspace(workspaceId),
)

const offNotification = onNotificationEvent(() => {
  void notifications.refreshUnread()
})
const offStatus = onRealtimeStatus((status) => {
  realtimeStatus.value = status
  if (status === 'connected') {
    void notifications.refreshUnread()
  }
})

onBeforeUnmount(() => {
  offNotification()
  offStatus()
  disconnectRealtime()
})

function onSwitch(workspaceId: number): void {
  workspaceStore.select(workspaceId)
  void router.push({ name: 'workspace-detail', params: { workspaceId } })
}

function openNotifications(): void {
  notificationVisible.value = true
  void notifications.load()
}

function messageOf(item: Notification): string {
  const message = item.payload?.message
  return typeof message === 'string' ? message : item.type
}
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <RouterLink class="brand" to="/">TeamFlow</RouterLink>
      <span class="tagline">多租户团队协作与任务管理</span>
      <div v-if="auth.isAuthenticated" class="header-right">
        <el-tag v-if="statusLabel" size="small" :type="statusType">{{ statusLabel }}</el-tag>
        <el-select
          :model-value="workspaceStore.currentId"
          placeholder="选择工作区"
          size="small"
          class="workspace-switcher"
          @change="onSwitch"
        >
          <el-option
            v-for="workspace in workspaceStore.workspaces"
            :key="workspace.id"
            :label="workspace.name"
            :value="workspace.id"
          />
        </el-select>
        <el-badge :value="notifications.unread" :hidden="notifications.unread === 0">
          <el-button text size="small" @click="openNotifications">通知</el-button>
        </el-badge>
        <span class="user">{{ auth.currentUser?.displayName }}</span>
      </div>
    </header>
    <main class="app-main">
      <RouterView />
    </main>

    <el-drawer v-model="notificationVisible" title="通知" size="360px">
      <div v-loading="notifications.loading">
        <el-empty v-if="notifications.items.length === 0" description="暂无通知" />
        <div
          v-for="item in notifications.items"
          :key="item.id"
          class="notification"
          :class="{ unread: item.readAt === null }"
        >
          <div class="notification-text">{{ messageOf(item) }}</div>
          <div class="notification-meta">
            <span>{{ new Date(item.createdAt).toLocaleString() }}</span>
            <el-button
              v-if="item.readAt === null"
              link
              size="small"
              @click="notifications.markRead(item.id)"
            >
              标记已读
            </el-button>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button size="small" :disabled="notifications.unread === 0" @click="notifications.markAll()">
          全部已读
        </el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.header-right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.workspace-switcher {
  width: 180px;
}

.user {
  font-size: 13px;
  color: var(--tf-muted);
}

.notification {
  padding: 10px 0;
  border-bottom: 1px solid var(--tf-border);
}

.notification.unread .notification-text {
  font-weight: 600;
}

.notification-text {
  font-size: 13px;
}

.notification-meta {
  display: flex;
  justify-content: space-between;
  margin-top: 6px;
  color: var(--tf-muted);
  font-size: 12px;
}
</style>
