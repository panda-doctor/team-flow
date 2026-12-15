<script setup lang="ts">
// 文档中心：列表 + Markdown 编辑/预览 + 新建/保存/删除；VIEWER 只读。
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { renderMarkdown } from '@/utils/markdown'
import { useWorkspaceStore } from '@/stores/workspace'
import { useAuthStore } from '@/stores/auth'
import { apiErrorMessage, toApiError } from '@/api/errors'
import { onDocumentEvent } from '@/realtime/stomp'
import { canManageProjects } from '@/api/workspaces'
import {
  createDocument,
  deleteDocument,
  getDocument,
  listDocuments,
  updateDocument,
  type DocumentItem,
  type DocumentSummary,
} from '@/api/documents'

const route = useRoute()
const workspaceStore = useWorkspaceStore()
const auth = useAuthStore()

const workspaceId = computed(() => Number(route.params.workspaceId))
const canEdit = computed(() => workspaceStore.current?.role !== undefined && workspaceStore.current?.role !== 'VIEWER')
const canDeleteSelected = computed(() => {
  if (!selected.value) {
    return false
  }
  return selected.value.createdBy === auth.currentUser?.id || canManageProjects(workspaceStore.current?.role)
})

const documents = ref<DocumentSummary[]>([])
const total = ref(0)
const page = ref(0)
const size = 20
const loading = ref(false)
const saving = ref(false)

const selected = ref<DocumentItem | null>(null)
const mode = ref<'view' | 'edit' | 'create'>('view')
const form = reactive({ title: '', contentMd: '' })
const saved = reactive({ title: '', contentMd: '' })
const conflict = ref<DocumentItem | null>(null)

const isDirty = computed(() =>
  mode.value !== 'view' && (form.title !== saved.title || form.contentMd !== saved.contentMd))

const previewHtml = computed(() => renderMarkdown(form.contentMd || ''))

async function refreshList(): Promise<void> {
  const data = await listDocuments(workspaceId.value, page.value, size)
  documents.value = data.items
  total.value = data.total
}

async function load(): Promise<void> {
  loading.value = true
  try {
    await refreshList()
    await workspaceStore.ensureLoaded(workspaceId.value)
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载文档失败'))
  } finally {
    loading.value = false
  }
}

function applyDocument(detail: DocumentItem): void {
  selected.value = detail
  form.title = detail.title
  form.contentMd = detail.contentMd
  Object.assign(saved, { title: detail.title, contentMd: detail.contentMd })
  mode.value = 'view'
  conflict.value = null
}

async function selectDocument(document: DocumentSummary): Promise<void> {
  if (!(await confirmDiscard())) {
    return
  }
  try {
    applyDocument(await getDocument(workspaceId.value, document.id))
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '加载文档失败'))
  }
}

async function openRequestedDocument(): Promise<void> {
  const raw = route.query.documentId
  const id = typeof raw === 'string' ? Number(raw) : NaN
  if (!Number.isInteger(id) || id <= 0 || selected.value?.id === id) {
    return
  }
  try {
    applyDocument(await getDocument(workspaceId.value, id))
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '文档不存在或已不可见'))
  }
}

function reloadSelectedAfterRemoteUpdate(id: number): void {
  void getDocument(workspaceId.value, id).then((detail) => {
    if (selected.value?.id === id && mode.value === 'view' && !isDirty.value) {
      applyDocument(detail)
    }
  }).catch((error) => {
    if (toApiError(error).status === 404) {
      selected.value = null
      form.title = ''
      form.contentMd = ''
      Object.assign(saved, { title: '', contentMd: '' })
      mode.value = 'view'
      conflict.value = null
    }
  })
}

function handleDocumentEvent(payload: Record<string, unknown>): void {
  const type = typeof payload.type === 'string' ? payload.type : ''
  if (!type.startsWith('DOCUMENT_')) {
    return
  }
  void refreshList().catch(() => {
    // 实时刷新列表失败不打断当前编辑，下一次打开或重试会重新拉取快照
  })
  const resourceId = typeof payload.resourceId === 'number' ? payload.resourceId : null
  if (resourceId === null || selected.value?.id !== resourceId) {
    return
  }
  if (type === 'DOCUMENT_DELETED') {
    if (isDirty.value) {
      ElMessage.warning('当前文档已被删除，本地未保存内容仍保留')
      return
    }
    selected.value = null
    form.title = ''
    form.contentMd = ''
    Object.assign(saved, { title: '', contentMd: '' })
    mode.value = 'view'
    conflict.value = null
    ElMessage.warning('当前文档已被删除')
    return
  }
  if (mode.value === 'view' && !isDirty.value) {
    reloadSelectedAfterRemoteUpdate(resourceId)
  } else {
    ElMessage.warning('当前文档已被其他成员更新，本地未保存内容已保留')
  }
}

async function startCreate(): Promise<void> {
  if (!(await confirmDiscard())) {
    return
  }
  selected.value = null
  form.title = ''
  form.contentMd = ''
  Object.assign(saved, { title: '', contentMd: '' })
  conflict.value = null
  mode.value = 'create'
}

function startEdit(): void {
  if (selected.value) {
    Object.assign(saved, { title: form.title, contentMd: form.contentMd })
    conflict.value = null
    mode.value = 'edit'
  }
}

function cancelEdit(): void {
  form.title = saved.title
  form.contentMd = saved.contentMd
  mode.value = 'view'
}

async function confirmDiscard(): Promise<boolean> {
  if (!isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm('当前修改尚未保存，确认放弃？', '未保存的修改', { type: 'warning' })
    return true
  } catch {
    return false
  }
}

async function save(): Promise<void> {
  if (!form.title.trim()) {
    ElMessage.warning('请输入文档标题')
    return
  }
  saving.value = true
  try {
    if (mode.value === 'create') {
      const created = await createDocument(workspaceId.value, {
        title: form.title.trim(),
        contentMd: form.contentMd,
      })
      selected.value = created
      Object.assign(saved, { title: created.title, contentMd: created.contentMd })
      conflict.value = null
      mode.value = 'view'
      ElMessage.success('文档已创建')
    } else if (selected.value) {
      const updated = await updateDocument(workspaceId.value, selected.value.id, {
        title: form.title.trim(),
        contentMd: form.contentMd,
        version: selected.value.version,
      })
      selected.value = updated
      Object.assign(saved, { title: updated.title, contentMd: updated.contentMd })
      conflict.value = null
      mode.value = 'view'
      ElMessage.success('文档已保存')
    }
    await load()
  } catch (error) {
    if (toApiError(error).status === 409 && selected.value) {
      try {
        conflict.value = await getDocument(workspaceId.value, selected.value.id)
        // 不覆盖 form/saved：本地草稿必须保留，由用户明确选择加载最新或覆盖保存。
        ElMessage.error('文档已被其他人修改，本地草稿已保留')
      } catch (refreshError) {
        ElMessage.error(apiErrorMessage(refreshError, '获取最新文档失败'))
      }
    } else {
      ElMessage.error(apiErrorMessage(error, '保存失败，可能需要 MEMBER 及以上角色'))
    }
  } finally {
    saving.value = false
  }
}

async function remove(): Promise<void> {
  if (!selected.value) {
    return
  }
  try {
    await ElMessageBox.confirm(`确认删除文档「${selected.value.title}」？`, '删除文档', { type: 'warning' })
  } catch {
    return
  }
  try {
    await deleteDocument(workspaceId.value, selected.value.id)
    selected.value = null
    form.title = ''
    form.contentMd = ''
    mode.value = 'view'
    ElMessage.success('文档已删除')
    await load()
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '删除失败，只有作者或 MANAGER 及以上可以删除'))
  }
}

async function loadLatestVersion(): Promise<void> {
  if (!conflict.value) {
    return
  }
  selected.value = conflict.value
  form.title = conflict.value.title
  form.contentMd = conflict.value.contentMd
  Object.assign(saved, { title: conflict.value.title, contentMd: conflict.value.contentMd })
  conflict.value = null
  mode.value = 'view'
  ElMessage.info('已加载最新版本')
}

async function overwriteWithLocalDraft(): Promise<void> {
  if (!conflict.value || !selected.value) {
    return
  }
  saving.value = true
  try {
    const updated = await updateDocument(workspaceId.value, selected.value.id, {
      title: form.title.trim(),
      contentMd: form.contentMd,
      version: conflict.value.version,
    })
    selected.value = updated
    Object.assign(saved, { title: updated.title, contentMd: updated.contentMd })
    conflict.value = null
    mode.value = 'view'
    ElMessage.success('已用本地草稿保存')
    await load()
  } catch (error) {
    if (toApiError(error).status === 409) {
      conflict.value = await getDocument(workspaceId.value, selected.value.id).catch(() => conflict.value)
      ElMessage.error('文档再次被修改，本地草稿仍保留，请重新选择')
    } else {
      ElMessage.error(apiErrorMessage(error, '保存失败'))
    }
  } finally {
    saving.value = false
  }
}

watch(workspaceId, () => {
  selected.value = null
  page.value = 0
  mode.value = 'view'
  documents.value = []
  conflict.value = null
  form.title = ''
  form.contentMd = ''
  Object.assign(saved, { title: '', contentMd: '' })
  void load()
})

function handleBeforeUnload(event: BeforeUnloadEvent): void {
  if (isDirty.value) {
    event.preventDefault()
    event.returnValue = ''
  }
}

onBeforeRouteLeave(async () => {
  if (!isDirty.value) {
    return true
  }
  return confirmDiscard()
})
onBeforeRouteUpdate(async () => {
  if (!isDirty.value) {
    return true
  }
  return confirmDiscard()
})

onMounted(() => {
  window.addEventListener('beforeunload', handleBeforeUnload)
  void load().then(openRequestedDocument)
})

const offDocumentEvent = onDocumentEvent(handleDocumentEvent)

onBeforeUnmount(() => {
  offDocumentEvent()
  window.removeEventListener('beforeunload', handleBeforeUnload)
})
</script>

<template>
  <section class="page">
    <div class="page-head">
      <div>
        <el-button link @click="$router.push({ name: 'workspace-detail', params: { workspaceId } })">← 返回工作区</el-button>
        <h1>文档中心</h1>
        <p class="muted">Markdown 编辑与预览 · 当前工作区：{{ workspaceStore.current?.name ?? '-' }}</p>
      </div>
      <div class="actions">
        <el-button v-if="canEdit" type="primary" @click="startCreate">新建文档</el-button>
      </div>
    </div>

    <div class="layout">
      <aside v-loading="loading" class="doc-list">
        <el-empty v-if="documents.length === 0" :image-size="50" description="还没有文档" />
        <div
          v-for="document in documents"
          :key="document.id"
          class="doc-item"
          :class="{ active: selected?.id === document.id }"
          @click="selectDocument(document)"
        >
          <div class="doc-title">{{ document.title }}</div>
          <div class="doc-time">{{ new Date(document.updatedAt).toLocaleString() }}</div>
        </div>
        <el-pagination
          v-if="total > size"
          small
          layout="prev, pager, next"
          :total="total"
          :page-size="size"
          :current-page="page + 1"
          @current-change="(value: number) => { page = value - 1; load() }"
        />
      </aside>

      <main class="editor">
        <el-empty v-if="!selected && mode !== 'create'" description="选择或新建一篇文档" />
        <template v-else>
          <div class="editor-head">
            <el-input v-if="mode !== 'view'" v-model="form.title" maxlength="200" placeholder="文档标题" />
            <h2 v-else>{{ form.title }}</h2>
            <div class="actions">
              <template v-if="canEdit">
                <el-button v-if="mode === 'view'" @click="startEdit">编辑</el-button>
                <el-button v-if="mode !== 'view'" type="primary" :loading="saving" @click="save">保存</el-button>
                <el-button v-if="mode !== 'view'" @click="cancelEdit">取消</el-button>
                <el-button v-if="mode === 'view' && selected && canDeleteSelected" type="danger" plain @click="remove">
                  删除
                </el-button>
              </template>
            </div>
          </div>

          <el-alert v-if="conflict" type="warning" :closable="false" class="conflict-alert">
            <div class="conflict-row">
              <span>文档已被其他人修改。你的本地草稿仍保留，可选择加载最新版本或以本地草稿覆盖保存。</span>
              <el-button size="small" @click="loadLatestVersion">加载最新版本</el-button>
              <el-button size="small" type="primary" :loading="saving" @click="overwriteWithLocalDraft">
                用本地草稿覆盖
              </el-button>
            </div>
          </el-alert>

          <el-input
            v-if="mode !== 'view'"
            v-model="form.contentMd"
            type="textarea"
            :rows="16"
            maxlength="100000"
            placeholder="使用 Markdown 编写内容…"
          />
          <!-- eslint-disable-next-line vue/no-v-html -- 内容已通过 DOMPurify 清洗 -->
          <div v-else class="preview" v-html="previewHtml" />
        </template>
      </main>
    </div>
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

.layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.doc-list {
  border: 1px solid var(--tf-border);
  border-radius: 10px;
  padding: 8px;
  background: var(--tf-surface);
  min-height: 240px;
}

.doc-item {
  padding: 8px;
  border-radius: 8px;
  cursor: pointer;
}

.doc-item.active {
  background: rgba(64, 158, 255, 0.12);
}

.doc-title {
  font-size: 14px;
  font-weight: 600;
}

.doc-time {
  color: var(--tf-muted);
  font-size: 12px;
}

.editor {
  border: 1px solid var(--tf-border);
  border-radius: 10px;
  padding: 16px;
  background: #fff;
  min-height: 320px;
}

.editor-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.preview {
  line-height: 1.7;
}

.conflict-alert {
  margin-bottom: 12px;
}

.conflict-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.preview :deep(pre) {
  background: #f5f7fa;
  padding: 8px;
  border-radius: 6px;
  overflow-x: auto;
}
</style>
