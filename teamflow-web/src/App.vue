<script setup lang="ts">
// 应用外壳：固定顶栏（工作区切换、实时状态、通知）+ 路由出口。
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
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
import { onSessionExpired } from '@/api/session'
import { apiErrorMessage } from '@/api/errors'

const auth = useAuthStore()
const workspaceStore = useWorkspaceStore()
const notifications = useNotificationStore()
const router = useRouter()
const route = useRoute()
const standalone = computed(() => route.meta.standalone === true)
// 首次导航会等待 auth.bootstrap()；直接打开入口页时先用深色底避免白屏闪烁
const initialPath = typeof window !== 'undefined'
  ? window.location.pathname.replace(/\/+$/, '') || '/'
  : ''
const welcomeEntry = initialPath === '/' || initialPath === '/welcome'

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
  if (notificationVisible.value) {
    void loadOpenNotifications()
  }
})
const offStatus = onRealtimeStatus((status) => {
  realtimeStatus.value = status
  if (status === 'connected') {
    void notifications.refreshUnread()
  }
})
const offSessionExpired = onSessionExpired(() => {
  const current = router.currentRoute.value
  // 首次导航尚未解析完成时 currentRoute 可能是 START_LOCATION，此时不能把公开页误跳登录。
  if (current.matched.length > 0 && !current.meta.public) {
    void router.replace({ name: 'login', query: { redirect: current.fullPath } })
  }
})

onBeforeUnmount(() => {
  offNotification()
  offStatus()
  offSessionExpired()
  disconnectRealtime()
})

function onSwitch(workspaceId: number): void {
  workspaceStore.select(workspaceId)
  void router.push({ name: 'workspace-detail', params: { workspaceId } })
}

function showNotificationError(error: unknown, fallback: string): void {
  ElMessage.error(apiErrorMessage(error, fallback))
}

async function openNotifications(): Promise<void> {
  notificationVisible.value = true
  try {
    await notifications.load()
  } catch (error) {
    showNotificationError(error, '加载通知失败')
  }
}

async function loadOpenNotifications(): Promise<void> {
  try {
    await notifications.load()
  } catch (error) {
    showNotificationError(error, '刷新通知失败')
  }
}

async function loadMoreNotifications(): Promise<void> {
  try {
    await notifications.loadMore()
  } catch (error) {
    showNotificationError(error, '加载更多通知失败')
  }
}

async function markNotificationRead(id: number): Promise<void> {
  try {
    await notifications.markRead(id)
  } catch (error) {
    showNotificationError(error, '标记已读失败')
  }
}

async function markAllNotifications(): Promise<void> {
  try {
    await notifications.markAll()
  } catch (error) {
    showNotificationError(error, '全部标记已读失败')
  }
}

function messageOf(item: Notification): string {
  const message = item.payload?.message
  return typeof message === 'string' ? message : item.type
}
</script>

<template>
  <div v-if="route.matched.length === 0 && welcomeEntry" class="app-boot" aria-hidden="true">
    <span class="app-boot__glow"></span>
  </div>
  <RouterView v-else-if="route.matched.length === 0" />
  <RouterView v-else-if="standalone" />
  <div v-else class="app-shell">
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
        <RouterLink class="user" to="/account" title="账号与安全">
          {{ auth.currentUser?.displayName }} · 账号与安全
        </RouterLink>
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
              @click="markNotificationRead(item.id)"
            >
              标记已读
            </el-button>
          </div>
        </div>
        <div v-if="notifications.hasMore" class="notifications-more">
          <el-button
            size="small"
            :loading="notifications.loadingMore"
            @click="loadMoreNotifications"
          >
            加载更多
          </el-button>
        </div>
      </div>
      <template #footer>
        <el-button size="small" :disabled="notifications.unread === 0" @click="markAllNotifications">
          全部已读
        </el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.app-boot {
  position: fixed;
  inset: 0;
  z-index: 900;
  overflow: hidden;
  background: #050814;
}

.app-boot__glow {
  position: absolute;
  inset: -25%;
  background:
    radial-gradient(circle at 50% 44%, rgba(99, 102, 241, 0.3), transparent 34%),
    radial-gradient(circle at 62% 62%, rgba(56, 189, 248, 0.12), transparent 38%);
}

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
  text-decoration: none;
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

.notifications-more {
  margin-top: 12px;
  text-align: center;
}

@media (max-width: 768px) {
  .header-right {
    flex-wrap: wrap;
    justify-content: flex-end;
    gap: 8px;
  }

  .workspace-switcher {
    width: 140px;
  }
}
</style>
