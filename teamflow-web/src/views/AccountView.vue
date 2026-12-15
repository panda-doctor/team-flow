<script setup lang="ts">
// 账号与安全：个人资料修改 + 登录会话列表/单设备撤销。
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { apiErrorMessage } from '@/api/errors'
import { getMe, listSessions, revokeSession, updateProfile, type LoginSession } from '@/api/users'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const profile = reactive({ displayName: auth.currentUser?.displayName ?? '' })
const sessions = ref<LoginSession[]>([])
const loadingSessions = ref(false)
const saving = ref(false)

async function syncProfile(): Promise<void> {
  try {
    const me = await getMe()
    profile.displayName = me.displayName
    if (auth.accessToken && auth.currentUser?.displayName !== me.displayName) {
      auth.applySession(auth.accessToken, me)
    }
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载个人资料失败'))
  }
}

async function loadSessions(): Promise<void> {
  loadingSessions.value = true
  try {
    sessions.value = await listSessions()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载登录会话失败'))
  } finally {
    loadingSessions.value = false
  }
}

async function saveProfile(): Promise<void> {
  const displayName = profile.displayName.trim()
  if (!displayName) {
    ElMessage.warning('请输入显示名称')
    return
  }
  saving.value = true
  try {
    const updated = await updateProfile({ displayName })
    if (auth.accessToken) {
      auth.applySession(auth.accessToken, updated)
    }
    profile.displayName = updated.displayName
    ElMessage.success('个人资料已更新')
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '更新个人资料失败'))
  } finally {
    saving.value = false
  }
}

async function onRevoke(session: LoginSession): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认撤销该登录会话（${session.userAgent || '未知设备'}）？撤销后该设备需要重新登录。`,
      '撤销会话',
      { type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await revokeSession(session.id)
    ElMessage.success('会话已撤销')
    await loadSessions()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '撤销会话失败'))
  }
}

function formatTime(value: string | null): string {
  return value ? new Date(value).toLocaleString() : '-'
}

onMounted(() => {
  void syncProfile()
  void loadSessions()
})
</script>

<template>
  <section class="page">
    <div class="page-head">
      <div>
        <h1>账号与安全</h1>
        <p class="muted">管理显示名称和当前账号的登录设备。撤销当前设备会话后需要重新登录。</p>
      </div>
    </div>

    <el-card shadow="never" class="account-card">
      <template #header>个人资料</template>
      <el-form label-position="top" class="profile-form">
        <el-form-item label="邮箱">
          <el-input :model-value="auth.currentUser?.email" disabled />
        </el-form-item>
        <el-form-item label="显示名称">
          <el-input v-model="profile.displayName" maxlength="80" placeholder="请输入显示名称" />
        </el-form-item>
        <el-button type="primary" :loading="saving" @click="saveProfile">保存资料</el-button>
      </el-form>
    </el-card>

    <el-card v-loading="loadingSessions" shadow="never" class="session-card">
      <template #header>登录会话（{{ sessions.length }}）</template>
      <el-empty v-if="sessions.length === 0" description="暂无登录会话" />
      <el-table v-else :data="sessions">
        <el-table-column label="设备" min-width="220">
          <template #default="{ row }">{{ row.userAgent || '未知设备' }}</template>
        </el-table-column>
        <el-table-column label="IP" width="160">
          <template #default="{ row }">{{ row.ipAddress || '-' }}</template>
        </el-table-column>
        <el-table-column label="登录时间" min-width="180">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="最近使用" min-width="180">
          <template #default="{ row }">{{ formatTime(row.lastUsedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="danger" @click="onRevoke(row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </section>
</template>

<style scoped>
.page-head {
  margin-bottom: 16px;
}

.muted {
  color: var(--tf-muted);
  margin: 4px 0 0;
}

.account-card,
.session-card {
  margin-bottom: 16px;
}

.profile-form {
  max-width: 480px;
}
</style>
