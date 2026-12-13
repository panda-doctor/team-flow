/** 当前工作区上下文：列表、当前选择与持久化，供切换器与各页面复用。 */
import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { canManage, listWorkspaces, type Workspace } from '@/api/workspaces'

const STORAGE_KEY = 'teamflow.workspaceId'

function readStoredId(): number | null {
  const raw = localStorage.getItem(STORAGE_KEY)
  if (!raw) {
    return null
  }
  const parsed = Number(raw)
  return Number.isFinite(parsed) ? parsed : null
}

export const useWorkspaceStore = defineStore('workspace', () => {
  const workspaces = ref<Workspace[]>([])
  const currentId = ref<number | null>(readStoredId())
  const loading = ref(false)

  const current = computed(() => workspaces.value.find((item) => item.id === currentId.value) ?? null)
  const canManageCurrent = computed(() => canManage(current.value?.role))

  async function load(): Promise<void> {
    loading.value = true
    try {
      workspaces.value = await listWorkspaces()
      if (currentId.value !== null && !workspaces.value.some((item) => item.id === currentId.value)) {
        currentId.value = workspaces.value[0]?.id ?? null
        persist()
      }
    } finally {
      loading.value = false
    }
  }

  function select(workspaceId: number): void {
    currentId.value = workspaceId
    persist()
  }

  function clear(): void {
    workspaces.value = []
    currentId.value = null
    localStorage.removeItem(STORAGE_KEY)
  }

  function persist(): void {
    if (currentId.value === null) {
      localStorage.removeItem(STORAGE_KEY)
      return
    }
    localStorage.setItem(STORAGE_KEY, String(currentId.value))
  }

  return { workspaces, currentId, current, canManageCurrent, loading, load, select, clear }
})
