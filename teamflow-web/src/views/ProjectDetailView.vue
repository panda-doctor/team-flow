<script setup lang="ts">
// 项目看板：五列拖拽、任务增删改、状态机与乐观锁由后端校验，失败后重新拉取。
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'
import { canManageProjects, listMembers, type Member } from '@/api/workspaces'
import { getProject, updateProject, type Project } from '@/api/projects'
import { createComment, deleteComment, listAllComments, type Comment } from '@/api/comments'
import {
  linkTaskDocument,
  listDocuments,
  listTaskDocuments,
  unlinkTaskDocument,
  type DocumentItem,
  type DocumentSummary,
} from '@/api/documents'
import { onCommentEvent, onDocumentEvent, onRealtimeStatus, onTaskEvent } from '@/realtime/stomp'
import { apiErrorMessage, toApiError } from '@/api/errors'
import {
  createTask,
  deleteTask,
  listTaskHistory,
  listAllTasks,
  moveTask,
  updateTask,
  type Task,
  type TaskPriority,
  type TaskStatus,
} from '@/api/tasks'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const workspaceStore = useWorkspaceStore()

const workspaceId = computed(() => Number(route.params.workspaceId))
const projectId = computed(() => Number(route.params.projectId))
const role = computed(() => workspaceStore.current?.role)
const canEditTask = computed(() => role.value !== undefined && role.value !== 'VIEWER')
const canManage = computed(() => canManageProjects(role.value))

const project = ref<Project | null>(null)
const loadError = ref<string | null>(null)
const writable = computed(() => canEditTask.value && project.value?.status !== 'ARCHIVED')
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

const commentVisible = ref(false)
const commentTask = ref<Task | null>(null)
const comments = ref<Comment[]>([])
const commentsLoading = ref(false)
const commentInput = ref('')
const commentSaving = ref(false)
const taskDocuments = ref<DocumentItem[]>([])
const workspaceDocuments = ref<DocumentSummary[]>([])
const linkDocumentId = ref<number | null>(null)
let hasLoaded = false
let taskReloadTimer: ReturnType<typeof setTimeout> | null = null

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
  loadError.value = null
  try {
    project.value = await getProject(workspaceId.value, projectId.value)
    members.value = await listMembers(workspaceId.value)
    tasks.value = await listAllTasks(workspaceId.value, projectId.value)
    hasLoaded = true
    await workspaceStore.ensureLoaded(workspaceId.value)
  } catch (error) {
    const status = toApiError(error).status
    if (status === 404) {
      await router.replace({ name: 'not-found', query: { message: '项目不存在或已不可见。' } })
    } else if (status === 403) {
      await router.replace({ name: 'forbidden', query: { message: '你没有权限查看该项目。' } })
    } else {
      loadError.value = apiErrorMessage(error, '项目加载失败，请稍后重试')
      ElMessage.error(loadError.value)
    }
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
    ElMessage.error(apiErrorMessage(error, '保存失败'))
    await load()
  } finally {
    saving.value = false
  }
}

async function performMove(task: Task, status: TaskStatus, before: Task | null): Promise<void> {
  const target = columnTasks(status).filter((item) => item.id !== task.id)
  const targetPosition = before ? before.position : (target.length > 0 ? target[target.length - 1]!.position + 1024 : 1024)
  try {
    await moveTask(workspaceId.value, task.id, {
      targetStatus: status,
      targetPosition,
      version: task.version,
    })
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '移动失败'))
  }
}

function onDragEnd(): void {
  dragging.value = null
}

function resolveDropTask(event: DragEvent): Task | null {
  const raw = event.dataTransfer?.getData('text/plain') ?? ''
  const id = Number(raw)
  if (Number.isInteger(id) && id > 0) {
    return tasks.value.find((task) => task.id === id) ?? null
  }
  return dragging.value
}

async function moveDroppedTask(status: TaskStatus, before: Task | null, event: DragEvent): Promise<void> {
  const task = resolveDropTask(event)
  if (!task) {
    return
  }
  await performMove(task, status, before)
  dragging.value = null
  await load()
}

async function moveTaskByKeyboard(task: Task, status: TaskStatus): Promise<void> {
  await performMove(task, status, null)
  await load()
}

function onTaskKeydown(event: KeyboardEvent, task: Task): void {
  if (event.target !== event.currentTarget) {
    return
  }
  if (!writable.value || !event.altKey || (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight')) {
    return
  }
  const currentIndex = columns.findIndex((column) => column.status === task.status)
  const targetIndex = currentIndex + (event.key === 'ArrowRight' ? 1 : -1)
  if (currentIndex < 0 || targetIndex < 0 || targetIndex >= columns.length) {
    return
  }
  event.preventDefault()
  event.stopPropagation()
  void moveTaskByKeyboard(task, columns[targetIndex]!.status)
}

function onDragStart(task: Task, event: DragEvent): void {
  dragging.value = task
  event.dataTransfer?.setData('text/plain', String(task.id))
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
  }
}

function onDropColumn(status: TaskStatus, event: DragEvent): void {
  if (resolveDropTask(event)) {
    void moveDroppedTask(status, null, event)
  }
}

function onDropBefore(status: TaskStatus, before: Task, event: DragEvent): void {
  const task = resolveDropTask(event)
  if (task && task.id !== before.id) {
    void moveDroppedTask(status, before, event)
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
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '删除失败，需要 MANAGER 及以上角色'))
  }
}

async function showHistory(task: Task): Promise<void> {
  historyTask.value = task
  historyVisible.value = true
  historyLoading.value = true
  try {
    history.value = await listTaskHistory(workspaceId.value, task.id)
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载历史失败'))
  } finally {
    historyLoading.value = false
  }
}

async function openComments(task: Task): Promise<void> {
  commentTask.value = task
  commentVisible.value = true
  await loadComments()
  await loadLinkedDocuments()
}

async function loadLinkedDocuments(): Promise<void> {
  if (!commentTask.value) {
    return
  }
  try {
    taskDocuments.value = await listTaskDocuments(workspaceId.value, commentTask.value.id)
    if (writable.value) {
      workspaceDocuments.value = (await listDocuments(workspaceId.value, 0, 100)).items
    }
  } catch {
    // 文档列表失败不影响评论
  }
}

async function linkDocument(): Promise<void> {
  if (!commentTask.value || linkDocumentId.value === null) {
    return
  }
  try {
    await linkTaskDocument(workspaceId.value, commentTask.value.id, linkDocumentId.value)
    linkDocumentId.value = null
    await loadLinkedDocuments()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '关联文档失败'))
  }
}

async function unlinkDocument(documentId: number): Promise<void> {
  if (!commentTask.value) {
    return
  }
  try {
    await unlinkTaskDocument(workspaceId.value, commentTask.value.id, documentId)
    await loadLinkedDocuments()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '解除关联失败'))
  }
}

async function loadComments(): Promise<void> {
  if (!commentTask.value) {
    return
  }
  commentsLoading.value = true
  try {
    comments.value = await listAllComments(workspaceId.value, commentTask.value.id)
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载评论失败'))
  } finally {
    commentsLoading.value = false
  }
}

async function submitComment(): Promise<void> {
  const task = commentTask.value
  const content = commentInput.value.trim()
  if (!task || !content) {
    return
  }
  commentSaving.value = true
  try {
    await createComment(workspaceId.value, task.id, content)
    commentInput.value = ''
    await loadComments()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '评论发送失败'))
  } finally {
    commentSaving.value = false
  }
}

async function removeComment(comment: Comment): Promise<void> {
  if (!commentTask.value) {
    return
  }
  try {
    await deleteComment(workspaceId.value, commentTask.value.id, comment.id)
    await loadComments()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '删除评论失败，只有作者或 ADMIN 及以上可以删除'))
  }
}

function canDeleteComment(comment: Comment): boolean {
  return writable.value
    && (comment.authorId === auth.currentUser?.id || role.value === 'OWNER' || role.value === 'ADMIN')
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
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '操作失败'))
  }
}

/** 多个任务事件在 300ms 内合并为一次拉取，避免高频事件造成请求风暴。 */
function scheduleTaskReload(): void {
  if (taskReloadTimer !== null) {
    clearTimeout(taskReloadTimer)
  }
  taskReloadTimer = setTimeout(() => {
    taskReloadTimer = null
    void load()
  }, 300)
}

const offTaskEvent = onTaskEvent(() => {
  scheduleTaskReload()
})
const offCommentEvent = onCommentEvent(() => {
  if (commentVisible.value) {
    void loadComments()
  }
})
// 断线重连后主动拉取一次快照，避免只依赖事件补齐
const offRealtimeStatus = onRealtimeStatus((status) => {
  // 首次连接不重复拉取；断线重连后补一次快照
  if (status === 'connected' && hasLoaded) {
    scheduleTaskReload()
    if (commentVisible.value) {
      void loadComments()
    }
  }
})
const offDocumentEvent = onDocumentEvent(() => {
  if (commentVisible.value) {
    void loadLinkedDocuments()
  }
})

onMounted(load)
onBeforeUnmount(() => {
  offTaskEvent()
  offCommentEvent()
  offRealtimeStatus()
  offDocumentEvent()
  if (taskReloadTimer !== null) {
    clearTimeout(taskReloadTimer)
  }
})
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
        <el-button v-if="loadError" size="small" @click="load">重试</el-button>
        <el-button v-if="canManage" size="small" @click="toggleArchive">
          {{ project?.status === 'ACTIVE' ? '归档项目' : '恢复项目' }}
        </el-button>
        <el-button v-if="writable" type="primary" @click="openCreate">新建任务</el-button>
      </div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" :title="loadError" class="load-error" />

    <p class="keyboard-hint">
      拖拽任务可调整状态和顺序；键盘聚焦任务后按 Alt + ←/→ 可移动状态。
    </p>
    <div class="board-scroll">
      <div class="board" role="region" aria-label="任务看板">
        <div
          v-for="column in columns"
          :key="column.status"
          class="column"
          role="group"
          :aria-label="`${column.label}：${columnTasks(column.status).length} 个任务`"
          @dragover.prevent
          @drop="onDropColumn(column.status, $event)"
        >
          <div class="column-head">
            <span>{{ column.label }}</span>
            <span class="count">{{ columnTasks(column.status).length }}</span>
          </div>
          <div class="cards" role="list">
            <div
              v-for="task in columnTasks(column.status)"
              :key="task.id"
              class="card"
              role="listitem"
              :tabindex="writable ? 0 : -1"
              :aria-keyshortcuts="writable ? 'Alt+ArrowLeft Alt+ArrowRight' : undefined"
              :draggable="writable"
              @dragstart="onDragStart(task, $event)"
              @dragend="onDragEnd"
              @keydown="onTaskKeydown($event, task)"
              @dragover.prevent
              @drop.stop="onDropBefore(column.status, task, $event)"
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
                <el-button v-if="writable" link size="small" @click="openEdit(task)">编辑</el-button>
                <el-button link size="small" @click="openComments(task)">评论</el-button>
                <el-button link size="small" @click="showHistory(task)">历史</el-button>
                <el-button v-if="canManage" link size="small" type="danger" @click="removeTask(task)">删除</el-button>
              </div>
            </div>
            <el-empty v-if="columnTasks(column.status).length === 0" :image-size="40" description="拖拽任务到这里" />
          </div>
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

    <el-drawer v-model="commentVisible" :title="`评论：${commentTask?.title ?? ''}`" size="420px">
      <div v-loading="commentsLoading" class="comments">
        <div class="linked-docs">
          <div class="linked-title">关联文档</div>
          <el-empty v-if="taskDocuments.length === 0" :image-size="40" description="暂无关联文档" />
          <div v-for="document in taskDocuments" :key="document.id" class="linked-item">
            <RouterLink
              class="linked-title-link"
              :to="{ name: 'documents', params: { workspaceId }, query: { documentId: document.id } }"
            >
              {{ document.title }}
            </RouterLink>
            <el-button v-if="writable" link size="small" type="danger" @click="unlinkDocument(document.id)">
              解除
            </el-button>
          </div>
          <div v-if="writable" class="link-form">
            <el-select v-model="linkDocumentId" placeholder="选择文档" size="small" clearable>
              <el-option
                v-for="document in workspaceDocuments"
                :key="document.id"
                :label="document.title"
                :value="document.id"
              />
            </el-select>
            <el-button size="small" :disabled="linkDocumentId === null" @click="linkDocument">关联</el-button>
          </div>
        </div>
        <el-empty v-if="comments.length === 0" description="还没有评论" />
        <div
          v-for="comment in comments"
          :key="comment.id"
          class="comment"
          :class="{ deleted: comment.deleted }"
        >
          <div class="comment-head">
            <span>{{ comment.deleted ? '已删除' : memberName(comment.authorId) }}</span>
            <span class="comment-time">{{ new Date(comment.createdAt).toLocaleString() }}</span>
          </div>
          <div class="comment-content">{{ comment.content }}</div>
          <el-button
            v-if="!comment.deleted && canDeleteComment(comment)"
            link
            size="small"
            type="danger"
            @click="removeComment(comment)"
          >
            删除
          </el-button>
        </div>
      </div>
      <template #footer>
        <div v-if="writable" class="comment-input">
          <el-input v-model="commentInput" type="textarea" :rows="2" maxlength="5000" placeholder="写下评论…" />
          <el-button type="primary" size="small" :loading="commentSaving" @click="submitComment">发送</el-button>
        </div>
        <span v-else class="muted">
          {{ project?.status === 'ARCHIVED' ? '项目已归档，评论只读' : '当前角色为只读，不能发表评论' }}
        </span>
      </template>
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

.load-error {
  margin-bottom: 12px;
}

.keyboard-hint {
  color: var(--tf-muted);
  font-size: 12px;
  margin: 0 0 8px;
}

.board-scroll {
  width: 100%;
  overflow-x: auto;
}

.board {
  display: grid;
  grid-template-columns: repeat(5, minmax(200px, 1fr));
  gap: 12px;
  align-items: start;
  min-width: 1060px;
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
}

.card[draggable="true"] {
  cursor: grab;
}

.card:focus-visible {
  outline: 2px solid var(--tf-primary);
  outline-offset: 2px;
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

.comments {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.comment {
  border-bottom: 1px solid var(--tf-border);
  padding-bottom: 10px;
}

.comment.deleted {
  opacity: 0.6;
}

.comment-head {
  display: flex;
  justify-content: space-between;
  color: var(--tf-muted);
  font-size: 12px;
}

.comment-content {
  margin: 6px 0;
  white-space: pre-wrap;
}

.comment-input {
  display: flex;
  gap: 8px;
  align-items: flex-end;
}

.linked-docs {
  border-bottom: 1px solid var(--tf-border);
  padding-bottom: 12px;
  margin-bottom: 12px;
}

.linked-title {
  font-weight: 600;
  margin-bottom: 6px;
}

.linked-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  padding: 4px 0;
}

.linked-title-link {
  color: var(--tf-primary);
  text-decoration: none;
}

.linked-title-link:hover,
.linked-title-link:focus-visible {
  text-decoration: underline;
}

.link-form {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

@media (max-width: 640px) {
  .page-head {
    flex-direction: column;
    align-items: stretch;
  }

  .actions {
    flex-wrap: wrap;
  }
}
</style>
