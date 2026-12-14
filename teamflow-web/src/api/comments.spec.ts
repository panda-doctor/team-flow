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
import { listAllComments } from './comments'

const comment = (id: number): Record<string, unknown> => ({
  id,
  authorId: 1,
  content: `comment ${id}`,
  deleted: false,
  createdAt: '',
})

describe('comments api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
  })

  it('loads every page until total is reached', async () => {
    vi.mocked(http.get)
      .mockResolvedValueOnce({
        data: { data: { items: [comment(1)], page: 0, size: 100, total: 2, totalPages: 1 } },
      })
      .mockResolvedValueOnce({
        data: { data: { items: [comment(2)], page: 1, size: 100, total: 2, totalPages: 1 } },
      })

    const result = await listAllComments(1, 2)

    expect(result).toHaveLength(2)
    expect(vi.mocked(http.get)).toHaveBeenCalledTimes(2)
    expect(vi.mocked(http.get)).toHaveBeenNthCalledWith(1, '/workspaces/1/tasks/2/comments', {
      params: { page: 0, size: 100 },
    })
  })

  it('stops on an empty page', async () => {
    vi.mocked(http.get).mockResolvedValueOnce({
      data: { data: { items: [], page: 0, size: 100, total: 0, totalPages: 0 } },
    })

    expect(await listAllComments(1, 2)).toHaveLength(0)
    expect(vi.mocked(http.get)).toHaveBeenCalledTimes(1)
  })
})
