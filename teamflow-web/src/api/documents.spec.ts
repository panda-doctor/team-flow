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
import { listDocuments, searchDocuments } from './documents'

describe('documents api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
  })

  it('passes pagination to document list', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { data: { items: [], page: 1, size: 20, total: 0, totalPages: 0 } },
    })

    await listDocuments(7, 1, 20)

    expect(http.get).toHaveBeenCalledWith('/workspaces/7/documents', {
      params: { page: 1, size: 20 },
    })
  })

  it('passes query, pagination and workspace scope to search', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { data: { items: [], page: 0, size: 20, total: 0, totalPages: 0 } },
    })

    await searchDocuments(7, '发布 Release', 0, 20)

    expect(http.get).toHaveBeenCalledWith('/workspaces/7/documents/search', {
      params: { q: '发布 Release', page: 0, size: 20 },
    })
  })
})
