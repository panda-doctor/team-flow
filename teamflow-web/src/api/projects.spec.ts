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
import { listProjects } from './projects'
import { canManageProjects } from './workspaces'

describe('projects api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
  })

  it('passes pagination, sort and status filter to the backend', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { data: { items: [], page: 1, size: 20, total: 0, totalPages: 0 } },
    })

    await listProjects(7, { page: 1, size: 20, sort: 'createdAt,desc', status: 'ARCHIVED' })

    expect(http.get).toHaveBeenCalledWith('/workspaces/7/projects', {
      params: { page: 1, size: 20, sort: 'createdAt,desc', status: 'ARCHIVED' },
    })
  })

  it('only allows OWNER/ADMIN/MANAGER to manage projects', () => {
    expect(canManageProjects('OWNER')).toBe(true)
    expect(canManageProjects('ADMIN')).toBe(true)
    expect(canManageProjects('MANAGER')).toBe(true)
    expect(canManageProjects('MEMBER')).toBe(false)
    expect(canManageProjects('VIEWER')).toBe(false)
    expect(canManageProjects(undefined)).toBe(false)
  })
})
