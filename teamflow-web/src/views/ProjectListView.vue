<script setup lang="ts">
// 项目列表：筛选、分页、创建/编辑/归档/删除；项目管理需要 MANAGER 及以上。
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useWorkspaceStore } from '@/stores/workspace'
import { canManageProjects } from '@/api/workspaces'
import { apiErrorMessage } from '@/api/errors'
import {
  createProject,
  deleteProject,
  listProjects,
  updateProject,
  type Project,
  type ProjectStatus,
} from '@/api/projects'

const route = useRoute()
const router = useRouter()
const workspaceStore = useWorkspaceStore()

const workspaceId = computed(() => Number(route.params.workspaceId))
const canManage = computed(() => canManageProjects(workspaceStore.current?.role))

const projects = ref<Project[]>([])
const total = ref(0)
const page = ref(0)
const size = ref(10)
const statusFilter = ref<ProjectStatus | ''>('')
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const editing = ref<Project | null>(null)
const form = reactive({ name: '', description: '' })

async function load(): Promise<void> {
  loading.value = true
  try {
    await workspaceStore.ensureLoaded(workspaceId.value)
    const data = await listProjects(workspaceId.value, {
      page: page.value,
      size: size.value,
      status: statusFilter.value || undefined,
    })
    projects.value = data.items
    total.value = data.total
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载项目失败'))
  } finally {
    loading.value = false
  }
}

/** 切换筛选时回到第一页，避免停留在超出新结果集的页码。 */
function onFilterChange(): void {
  page.value = 0
  void load()
}

function openCreate(): void {
  editing.value = null
  form.name = ''
  form.description = ''
  dialogVisible.value = true
}

function openEdit(project: Project): void {
  editing.value = project
  form.name = project.name
  form.description = project.description ?? ''
  dialogVisible.value = true
}

async function submit(): Promise<void> {
  if (!form.name.trim()) {
    ElMessage.warning('请输入项目名称')
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await updateProject(workspaceId.value, editing.value.id, {
        name: form.name.trim(),
        description: form.description || undefined,
        status: editing.value.status,
      })
      ElMessage.success('项目已更新')
    } else {
      await createProject(workspaceId.value, {
        name: form.name.trim(),
        description: form.description || undefined,
      })
      ElMessage.success('项目已创建')
    }
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '保存失败，可能需要 MANAGER 及以上角色'))
  } finally {
    saving.value = false
  }
}

async function toggleArchive(project: Project): Promise<void> {
  const next: ProjectStatus = project.status === 'ACTIVE' ? 'ARCHIVED' : 'ACTIVE'
  try {
    await updateProject(workspaceId.value, project.id, {
      name: project.name,
      description: project.description ?? undefined,
      status: next,
    })
    ElMessage.success(next === 'ARCHIVED' ? '项目已归档' : '项目已恢复')
    await load()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '操作失败'))
  }
}

async function remove(project: Project): Promise<void> {
  try {
    await ElMessageBox.confirm(`删除项目「${project.name}」会同时隐藏其任务，确认继续？`, '删除项目', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteProject(workspaceId.value, project.id)
    ElMessage.success('项目已删除')
    await load()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '删除失败'))
  }
}

watch(workspaceId, () => {
  page.value = 0
  statusFilter.value = ''
  void load()
}, { immediate: true })
</script>

<template>
  <section class="page">
    <div class="page-head">
      <div>
        <el-button link @click="router.push({ name: 'workspace-detail', params: { workspaceId } })">
          ← 返回工作区
        </el-button>
        <h1>项目</h1>
        <p class="muted">当前工作区：{{ workspaceStore.current?.name ?? '-' }} · 我的角色：{{ workspaceStore.current?.role }}</p>
      </div>
      <div class="actions">
        <el-select v-model="statusFilter" size="small" placeholder="全部状态" clearable style="width: 130px" @change="onFilterChange">
          <el-option label="ACTIVE" value="ACTIVE" />
          <el-option label="ARCHIVED" value="ARCHIVED" />
        </el-select>
        <el-button v-if="canManage" type="primary" @click="openCreate">新建项目</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="projects" empty-text="还没有项目">
      <el-table-column prop="name" label="名称" min-width="180" />
      <el-table-column prop="description" label="描述" min-width="220" />
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{ row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="320">
        <template #default="{ row }">
          <el-button link type="primary" @click="router.push({ name: 'project-detail', params: { workspaceId, projectId: row.id } })">
            看板
          </el-button>
          <el-button v-if="canManage" link @click="openEdit(row)">编辑</el-button>
          <el-button v-if="canManage" link @click="toggleArchive(row)">
            {{ row.status === 'ACTIVE' ? '归档' : '恢复' }}
          </el-button>
          <el-button v-if="canManage" link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      class="pager"
      layout="prev, pager, next"
      :total="total"
      :page-size="size"
      :current-page="page + 1"
      @current-change="(value: number) => { page = value - 1; load() }"
    />

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑项目' : '新建项目'" width="440px">
      <el-form label-position="top">
        <el-form-item label="名称">
          <el-input v-model="form.name" maxlength="120" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" maxlength="1000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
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
  align-items: center;
}

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
