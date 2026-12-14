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
import { listAllTasks } from './tasks'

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
})
