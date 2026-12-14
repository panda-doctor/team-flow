import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./http', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}))

import { http } from './http'
import { listAllTasks, moveTask, updateTask } from './tasks'

const task = (id: number): Record<string, unknown> => ({
  id,
  workspaceId: 1,
  projectId: 2,
  title: `Task ${id}`,
  description: null,
  status: 'TODO',
  priority: 'MEDIUM',
  assigneeId: null,
  dueDate: null,
  position: id * 1024,
  version: 0,
  createdBy: 1,
  createdAt: '',
  updatedAt: '',
})

describe('tasks api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
    vi.mocked(http.put).mockReset()
    vi.mocked(http.patch).mockReset()
  })

  it('loads every page until total is reached', async () => {
    vi.mocked(http.get)
      .mockResolvedValueOnce({
        data: { data: { items: [task(1)], page: 0, size: 100, total: 3, totalPages: 1 } },
      })
      .mockResolvedValueOnce({
        data: { data: { items: [task(2), task(3)], page: 1, size: 100, total: 3, totalPages: 1 } },
      })

    const result = await listAllTasks(1, 2)

    expect(result).toHaveLength(3)
    expect(vi.mocked(http.get)).toHaveBeenCalledTimes(2)
    expect(vi.mocked(http.get)).toHaveBeenNthCalledWith(1, '/workspaces/1/projects/2/tasks', {
      params: { page: 0, size: 100, sort: 'position,asc' },
    })
  })

  it('stops on an empty page', async () => {
    vi.mocked(http.get).mockResolvedValueOnce({
      data: { data: { items: [], page: 0, size: 100, total: 0, totalPages: 0 } },
    })

    expect(await listAllTasks(1, 2)).toHaveLength(0)
    expect(vi.mocked(http.get)).toHaveBeenCalledTimes(1)
  })

  it('sends version with task update payload', async () => {
    vi.mocked(http.put).mockResolvedValue({ data: { data: { id: 5, version: 4 } } })

    await updateTask(1, 5, { title: 'Renamed', priority: 'HIGH', version: 3 })

    expect(http.put).toHaveBeenCalledWith('/workspaces/1/tasks/5', {
      title: 'Renamed',
      priority: 'HIGH',
      version: 3,
    })
  })

  it('sends target status, position and version on move', async () => {
    vi.mocked(http.patch).mockResolvedValue({ data: { data: { id: 5, status: 'IN_PROGRESS' } } })

    await moveTask(1, 5, { targetStatus: 'IN_PROGRESS', targetPosition: 1024, version: 3 })

    expect(http.patch).toHaveBeenCalledWith('/workspaces/1/tasks/5/move', {
      targetStatus: 'IN_PROGRESS',
      targetPosition: 1024,
      version: 3,
    })
  })
})
