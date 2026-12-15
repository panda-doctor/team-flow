import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./http', () => ({
  http: { get: vi.fn(), post: vi.fn(), put: vi.fn(), patch: vi.fn(), delete: vi.fn() },
}))

import { http } from './http'
import { listAuditLogs } from './audit'

describe('audit api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
  })

  it('passes workspace scope and pagination', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { data: { items: [], page: 0, size: 20, total: 0, totalPages: 0 } },
    })

    await listAuditLogs(7, 2, 20)

    expect(http.get).toHaveBeenCalledWith('/workspaces/7/audit-logs', { params: { page: 2, size: 20 } })
  })
})
