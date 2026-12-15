<script setup lang="ts">
// 接受邀请：令牌校验、邮箱匹配与成员创建都在后端完成，页面只负责反馈结果。
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { acceptInvitation, type Workspace } from '@/api/workspaces'
import { useWorkspaceStore } from '@/stores/workspace'
import { apiErrorMessage } from '@/api/errors'

const route = useRoute()
const router = useRouter()
const workspaceStore = useWorkspaceStore()
const invitationToken = new URLSearchParams(route.hash.replace(/^#/, '')).get('token') ?? ''

const loading = ref(true)
const workspace = ref<Workspace | null>(null)
const error = ref<string | null>(null)

onMounted(async () => {
  if (!invitationToken) {
    error.value = '邀请链接缺少 Token'
    loading.value = false
    return
  }
  try {
    const joined = await acceptInvitation(invitationToken)
    workspace.value = joined
    workspaceStore.upsert(joined)
    try {
      await workspaceStore.load()
    } catch {
      // 接受邀请已成功；列表刷新失败时仍用 upsert 的当前工作区继续。
    }
    workspaceStore.select(joined.id)
    ElMessage.success('已加入工作区')
  } catch (cause) {
    error.value = apiErrorMessage(cause, '邀请无效、已过期，或与当前登录邮箱不匹配')
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <section v-loading="loading" class="card">
    <template v-if="workspace">
      <h1>已加入 {{ workspace.name }}</h1>
      <p class="muted">角色：{{ workspace.role }}</p>
      <el-button type="primary" @click="router.replace({ name: 'workspace-detail', params: { workspaceId: workspace.id } })">
        进入工作区
      </el-button>
    </template>
    <template v-else-if="error">
      <h1>无法接受邀请</h1>
      <p class="muted">{{ error }}</p>
      <el-button @click="router.replace({ name: 'workspaces' })">返回工作区列表</el-button>
    </template>
  </section>
</template>

<style scoped>
.muted {
  color: var(--tf-muted);
}
</style>
