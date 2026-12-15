<script setup lang="ts">
// 工作区列表：创建后可点击进入成员与邀请管理。
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'
import { createWorkspace } from '@/api/workspaces'
import { apiErrorMessage } from '@/api/errors'

const auth = useAuthStore()
const workspaceStore = useWorkspaceStore()
const router = useRouter()

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ name: '', description: '' })

async function load(): Promise<void> {
  try {
    await workspaceStore.load()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载工作区失败'))
  }
}

async function submit(): Promise<void> {
  if (!form.name.trim()) {
    ElMessage.warning('请输入工作区名称')
    return
  }
  saving.value = true
  try {
    const created = await createWorkspace({ name: form.name.trim(), description: form.description || undefined })
    workspaceStore.upsert(created)
    workspaceStore.select(created.id)
    dialogVisible.value = false
    form.name = ''
    form.description = ''
    ElMessage.success('工作区已创建')
    await router.push({ name: 'workspace-detail', params: { workspaceId: created.id } })
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '创建工作区失败'))
  } finally {
    saving.value = false
  }
}

async function logout(): Promise<void> {
  await auth.logout()
  await router.replace({ name: 'login' })
}

onMounted(load)
</script>

<template>
  <section class="page">
    <div class="page-head">
      <div>
        <h1>工作区</h1>
        <p class="muted">当前用户：{{ auth.currentUser?.displayName ?? '未登录' }}</p>
      </div>
      <div class="actions">
        <el-button type="primary" @click="dialogVisible = true">新建工作区</el-button>
        <el-button @click="logout">退出登录</el-button>
      </div>
    </div>

    <el-table v-loading="workspaceStore.loading" :data="workspaceStore.workspaces" empty-text="还没有工作区，先创建一个">
      <el-table-column prop="name" label="名称" min-width="160" />
      <el-table-column prop="description" label="描述" min-width="220" />
      <el-table-column prop="role" label="我的角色" width="120" />
      <el-table-column label="操作" width="140">
        <template #default="{ row }">
          <el-button link type="primary" @click="router.push({ name: 'workspace-detail', params: { workspaceId: row.id } })">
            进入
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" title="新建工作区" width="420px">
      <el-form label-position="top" @submit.prevent="submit">
        <el-form-item label="名称">
          <el-input v-model="form.name" maxlength="120" placeholder="例如：产品团队" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" maxlength="500" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">创建</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.muted {
  color: var(--tf-muted);
  margin: 4px 0 0;
}

.actions {
  display: flex;
  gap: 8px;
}
</style>
