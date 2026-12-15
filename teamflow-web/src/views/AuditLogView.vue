<script setup lang="ts">
// 审计日志查询：只对当前工作区 OWNER/ADMIN 开放，分页展示 action 与脱敏 changes。
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listAuditLogs, type AuditLogEntry } from '@/api/audit'
import { apiErrorMessage, toApiError } from '@/api/errors'
import { canManage } from '@/api/workspaces'
import { useWorkspaceStore } from '@/stores/workspace'

const route = useRoute()
const router = useRouter()
const workspaceStore = useWorkspaceStore()
const workspaceId = computed(() => Number(route.params.workspaceId))
const canView = computed(() => canManage(workspaceStore.current?.role))

const logs = ref<AuditLogEntry[]>([])
const total = ref(0)
const page = ref(0)
const size = 20
const loading = ref(false)

async function load(): Promise<void> {
  loading.value = true
  try {
    await workspaceStore.ensureLoaded(workspaceId.value)
    if (!canView.value) {
      await router.replace({
        name: 'forbidden',
        query: { message: '只有工作区 OWNER 或 ADMIN 可以查看审计日志。' },
      })
      logs.value = []
      total.value = 0
      return
    }
    const data = await listAuditLogs(workspaceId.value, page.value, size)
    logs.value = data.items
    total.value = data.total
  } catch (error) {
    if (toApiError(error).status === 403) {
      await router.replace({
        name: 'forbidden',
        query: { message: '只有工作区 OWNER 或 ADMIN 可以查看审计日志。' },
      })
      logs.value = []
      total.value = 0
    } else {
      ElMessage.error(apiErrorMessage(error, '加载审计日志失败'))
    }
  } finally {
    loading.value = false
  }
}

function changeText(changes: Record<string, unknown>): string {
  return JSON.stringify(changes)
}

watch(workspaceId, () => {
  page.value = 0
  void load()
}, { immediate: true })
</script>

<template>
  <section v-loading="loading" class="page">
    <div class="page-head">
      <div>
        <el-button link @click="$router.push({ name: 'workspace-detail', params: { workspaceId } })">
          ← 返回工作区
        </el-button>
        <h1>审计日志</h1>
        <p class="muted">工作区：{{ workspaceStore.current?.name ?? '-' }} · 每次写操作的关键变更</p>
      </div>
    </div>

    <el-card shadow="never">
      <el-empty v-if="logs.length === 0" description="暂无审计日志" />
      <el-table v-else :data="logs">
        <el-table-column prop="action" label="操作" min-width="190" />
        <el-table-column label="资源" min-width="140">
          <template #default="{ row }">
            {{ row.resourceType }}<span v-if="row.resourceId"> #{{ row.resourceId }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作者" width="110">
          <template #default="{ row }">{{ row.actorId ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="变更" min-width="320">
          <template #default="{ row }">
            <code class="changes">{{ changeText(row.changes) }}</code>
          </template>
        </el-table-column>
        <el-table-column label="时间" min-width="180">
          <template #default="{ row }">{{ new Date(row.createdAt).toLocaleString() }}</template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-if="total > size"
        class="pagination"
        layout="prev, pager, next"
        :total="total"
        :page-size="size"
        :current-page="page + 1"
        @current-change="(value: number) => { page = value - 1; load() }"
      />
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

.changes {
  word-break: break-all;
  font-size: 12px;
  white-space: pre-wrap;
}

.pagination {
  margin-top: 12px;
}
</style>
