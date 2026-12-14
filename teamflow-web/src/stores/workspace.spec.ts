import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('@/api/workspaces', () => ({
  listWorkspaces: vi.fn(async () => [
    { id: 1, name: 'Alpha', description: null, ownerId: 1, role: 'OWNER', createdAt: '' },
    { id: 2, name: 'Beta', description: null, ownerId: 2, role: 'MEMBER', createdAt: '' },
  ]),
  canManage: (role?: string) => role === 'OWNER' || role === 'ADMIN',
}))

import { useWorkspaceStore } from '@/stores/workspace'
import { listWorkspaces } from '@/api/workspaces'

describe('workspace store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
    vi.mocked(listWorkspaces).mockClear()
  })

  it('loads workspaces and exposes the current one', async () => {
    const store = useWorkspaceStore()

    await store.load()
    store.select(2)

    expect(store.workspaces).toHaveLength(2)
    expect(store.current?.name).toBe('Beta')
    expect(store.canManageCurrent).toBe(false)
    expect(localStorage.getItem('teamflow.workspaceId')).toBe('2')
  })

  it('falls back to the first workspace when the stored id is gone', async () => {
    localStorage.setItem('teamflow.workspaceId', '999')
    const store = useWorkspaceStore()

    await store.load()

    expect(store.current?.id).toBe(1)
  })

  it('clears selection and storage on logout', async () => {
    const store = useWorkspaceStore()
    await store.load()
    store.select(1)

    store.clear()

    expect(store.workspaces).toHaveLength(0)
    expect(store.currentId).toBeNull()
    expect(localStorage.getItem('teamflow.workspaceId')).toBeNull()
  })

  it('ensureLoaded loads once and selects the target workspace', async () => {
    const store = useWorkspaceStore()

    await store.ensureLoaded(2)
    expect(store.current?.id).toBe(2)
    expect(vi.mocked(listWorkspaces)).toHaveBeenCalledTimes(1)

    await store.ensureLoaded(1)
    expect(vi.mocked(listWorkspaces)).toHaveBeenCalledTimes(1)
    expect(store.currentId).toBe(1)
  })
})
