<script setup lang="ts">
// 项目看板：五列拖拽、任务增删改、状态机与乐观锁由后端校验，失败后重新拉取。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useWorkspaceStore } from '@/stores/workspace'
import { canManageProjects, listMembers, type Member } from '@/api/workspaces'
import { getProject, updateProject, type Project } from '@/api/projects'
import {
  createTask,
  deleteTask,
  listTaskHistory,
  listTasks,
  moveTask,
  updateTask,
  type Task,
  type TaskPriority,
  type TaskStatus,
} from '@/api/tasks'

const route = useRoute()
const router = useRouter()
const workspaceStore = useWorkspaceStore()

const workspaceId = computed(() => Number(route.params.workspaceId))
const projectId = computed(() => Number(route.params.projectId))
const role = computed(() => workspaceStore.current?.role)
const canEditTask = computed(() => role.value !== undefined && role.value !== 'VIEWER')
const canManage = computed(() => canManageProjects(role.value))

const project = ref<Project | null>(null)
const tasks = ref<Task[]>([])
const members = ref<Member[]>([])
const loading = ref(false)

const columns: { status: TaskStatus; label: string }[] = [
  { status: 'TODO', label: '待办' },
  { status: 'IN_PROGRESS', label: '进行中' },
  { status: 'BLOCKED', label: '阻塞' },
  { status: 'DONE', label: '完成' },
  { status: 'CANCELLED', label: '取消' },
]
const priorities: TaskPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT']

const dragging = ref<Task | null>(null)
const dialogVisible = ref(false)
const saving = ref(false)
const editing = ref<Task | null>(null)
const form = reactive<{
  title: string
  description: string
  priority: TaskPriority
  assigneeId: number | null
  dueDate: string | null
}>({ title: '', description: '', priority: 'MEDIUM', assigneeId: null, dueDate: null })

const historyVisible = ref(false)
const historyLoading = ref(false)
const historyTask = ref<Task | null>(null)
const history = ref<{ id: number; oldStatus: string | null; newStatus: string | null; createdAt: string }[]>([])

function byPosition(left: Task, right: Task): number {
  return left.position - right.position || left.id - right.id
}

function columnTasks(status: TaskStatus): Task[] {
  return tasks.value.filter((task) => task.status === status).sort(byPosition)
}

function memberName(userId: number | null): string {
  if (userId === null) {
    return '未指派'
  }
  return members.value.find((member) => member.userId === userId)?.displayName ?? `#${userId}`
}

async function load(): Promise<void> {
  loading.value = true
  try {
    project.value = await getProject(workspaceId.value, projectId.value)
    members.value = await listMembers(workspaceId.value)
    const page = await listTasks(workspaceId.value, projectId.value, { page: 0, size: 100, sort: 'position,asc' })
    tasks.value = page.items
    await workspaceStore.ensureLoaded(workspaceId.value)
  } catch {
    ElMessage.error('项目不存在或无权访问')
    await router.replace({ name: 'projects', params: { workspaceId: workspaceId.value } })
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  form.title = ''
  form.description = ''
  form.priority = 'MEDIUM'
  form.assigneeId = null
  form.dueDate = null
  dialogVisible.value = true
}

function openEdit(task: Task): void {
  editing.value = task
  form.title = task.title
  form.description = task.description ?? ''
  form.priority = task.priority
  form.assigneeId = task.assigneeId
  form.dueDate = task.dueDate
  dialogVisible.value = true
}

async function submit(): Promise<void> {
  if (!form.title.trim()) {
    ElMessage.warning('请输入任务标题')
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      await updateTask(workspaceId.value, editing.value.id, {
        title: form.title.trim(),
        description: form.description || undefined,
        priority: form.priority,
        assigneeId: form.assigneeId,
        dueDate: form.dueDate,
        version: editing.value.version,
      })
    } else {
      await createTask(workspaceId.value, projectId.value, {
        title: form.title.trim(),
        description: form.description || undefined,
        priority: form.priority,
        assigneeId: form.assigneeId,
        dueDate: form.dueDate,
      })
    }
    dialogVisible.value = false
    await load()
  } catch (error) {
    const status = (error as { response?: { status?: number } }).response?.status
    ElMessage.error(status === 409 ? '任务已被他人修改，请刷新后重试' : '保存失败')
    await load()
  } finally {
    saving.value = false
  }
}

async function moveTo(status: TaskStatus, before: Task | null): Promise<void> {
  const task = dragging.value
  if (!task) {
    return
  }
  const target = columnTasks(status).filter((item) => item.id !== task.id)
  const targetPosition = before ? before.position : (target.length > 0 ? target[target.length - 1]!.position + 1024 : 1024)
  try {
    await moveTask(workspaceId.value, task.id, {
      targetStatus: status,
      targetPosition,
      version: task.version,
    })
  } catch (error) {
    const status0 = (error as { response?: { status?: number } }).response?.status
    ElMessage.error(status0 === 409 ? '移动冲突：任务已被他人修改或状态不允许' : '移动失败')
  } finally {
    dragging.value = null
    await load()
  }
}

function onDragStart(task: Task): void {
  dragging.value = task
}

function onDropColumn(status: TaskStatus): void {
  if (dragging.value) {
    void moveTo(status, null)
  }
}

function onDropBefore(status: TaskStatus, before: Task): void {
  if (dragging.value && dragging.value.id !== before.id) {
    void moveTo(status, before)
  }
}

async function removeTask(task: Task): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除任务「${task.title}」？`, '删除任务', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteTask(workspaceId.value, task.id)
    ElMessage.success('任务已删除')
    await load()
  } catch {
    ElMessage.error('删除失败，需要 MANAGER 及以上角色')
  }
}

async function showHistory(task: Task): Promise<void> {
  historyTask.value = task
  historyVisible.value = true
  historyLoading.value = true
  try {
    history.value = await listTaskHistory(workspaceId.value, task.id)
  } catch {
    ElMessage.error('加载历史失败')
  } finally {
    historyLoading.value = false
  }
}

async function toggleArchive(): Promise<void> {
  if (!project.value) {
    return
  }
  try {
    project.value = await updateProject(workspaceId.value, project.value.id, {
      name: project.value.name,
      description: project.value.description ?? undefined,
      status: project.value.status === 'ACTIVE' ? 'ARCHIVED' : 'ACTIVE',
    })
  } catch {
    ElMessage.error('操作失败')
  }
}

onMounted(load)
</script>

<template>
  <section v-loading="loading" class="page">
    <div class="page-head">
      <div>
        <el-button link @click="router.push({ name: 'projects', params: { workspaceId } })">← 返回项目列表</el-button>
        <h1>{{ project?.name ?? '项目' }}</h1>
        <p class="muted">
          状态：{{ project?.status }} · {{ project?.description || '暂无描述' }}
        </p>
      </div>
      <div class="actions">
        <el-button v-if="canManage" size="small" @click="toggleArchive">
          {{ project?.status === 'ACTIVE' ? '归档项目' : '恢复项目' }}
        </el-button>
        <el-button v-if="canEditTask" type="primary" @click="openCreate">新建任务</el-button>
      </div>
    </div>

    <div class="board">
      <div
        v-for="column in columns"
        :key="column.status"
        class="column"
        @dragover.prevent
        @drop="onDropColumn(column.status)"
      >
        <div class="column-head">
          <span>{{ column.label }}</span>
          <span class="count">{{ columnTasks(column.status).length }}</span>
        </div>
        <div class="cards">
          <div
            v-for="task in columnTasks(column.status)"
            :key="task.id"
            class="card"
            :draggable="canEditTask"
            @dragstart="onDragStart(task)"
            @dragover.prevent
            @drop.stop="onDropBefore(column.status, task)"
          >
            <div class="card-title">
              <span>{{ task.title }}</span>
              <el-tag size="small" :type="task.priority === 'URGENT' ? 'danger' : task.priority === 'HIGH' ? 'warning' : 'info'">
                {{ task.priority }}
              </el-tag>
            </div>
            <div class="card-meta">
              <span>{{ memberName(task.assigneeId) }}</span>
              <span v-if="task.dueDate">{{ task.dueDate }}</span>
            </div>
            <div class="card-actions">
              <el-button v-if="canEditTask" link size="small" @click="openEdit(task)">编辑</el-button>
              <el-button link size="small" @click="showHistory(task)">历史</el-button>
              <el-button v-if="canManage" link size="small" type="danger" @click="removeTask(task)">删除</el-button>
            </div>
          </div>
          <el-empty v-if="columnTasks(column.status).length === 0" :image-size="40" description="拖拽任务到这里" />
        </div>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑任务' : '新建任务'" width="480px">
      <el-form label-position="top">
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="200" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="5000" />
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="form.priority">
            <el-option v-for="priority in priorities" :key="priority" :label="priority" :value="priority" />
          </el-select>
        </el-form-item>
        <el-form-item label="负责人">
          <el-select v-model="form.assigneeId" clearable placeholder="未指派">
            <el-option v-for="member in members" :key="member.userId" :label="member.displayName" :value="member.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="截止日期">
          <el-date-picker v-model="form.dueDate" type="date" value-format="YYYY-MM-DD" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="historyVisible" :title="`任务历史：${historyTask?.title ?? ''}`" size="380px">
      <div v-loading="historyLoading">
        <el-timeline v-if="history.length > 0">
          <el-timeline-item v-for="item in history" :key="item.id" :timestamp="item.createdAt">
            {{ item.oldStatus ?? '-' }} → {{ item.newStatus ?? '-' }}
          </el-timeline-item>
        </el-timeline>
        <el-empty v-else description="暂无状态变更" />
      </div>
    </el-drawer>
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

.board {
  display: grid;
  grid-template-columns: repeat(5, minmax(200px, 1fr));
  gap: 12px;
  align-items: start;
}

.column {
  background: var(--tf-surface);
  border: 1px solid var(--tf-border);
  border-radius: 10px;
  padding: 10px;
  min-height: 220px;
}

.column-head {
  display: flex;
  justify-content: space-between;
  font-weight: 600;
  margin-bottom: 8px;
}

.count {
  color: var(--tf-muted);
  font-weight: 400;
}

.cards {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.card {
  border: 1px solid var(--tf-border);
  border-radius: 8px;
  padding: 10px;
  background: #fff;
  cursor: grab;
}

.card-title {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 14px;
}

.card-meta {
  display: flex;
  justify-content: space-between;
  color: var(--tf-muted);
  font-size: 12px;
  margin-top: 8px;
}

.card-actions {
  margin-top: 6px;
}
</style>
