<script setup lang="ts">
// 应用外壳：固定顶栏（含工作区切换器）+ 路由出口。
import { watch } from 'vue'
import { RouterLink, RouterView, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'

const auth = useAuthStore()
const workspaceStore = useWorkspaceStore()
const router = useRouter()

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
    } else {
      workspaceStore.clear()
    }
  },
  { immediate: true },
)

function onSwitch(workspaceId: number): void {
  workspaceStore.select(workspaceId)
  void router.push({ name: 'workspace-detail', params: { workspaceId } })
}
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <RouterLink class="brand" to="/">TeamFlow</RouterLink>
      <span class="tagline">多租户团队协作与任务管理</span>
      <div v-if="auth.isAuthenticated" class="header-right">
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
        <span class="user">{{ auth.currentUser?.displayName }}</span>
      </div>
    </header>
    <main class="app-main">
      <RouterView />
    </main>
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
</style>
