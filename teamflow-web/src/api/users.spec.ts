import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./http', () => ({
  http: {
    get: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
  },
}))

import { http } from './http'
import { listSessions, revokeSession, updateProfile } from './users'

describe('users api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
    vi.mocked(http.patch).mockReset()
    vi.mocked(http.delete).mockReset()
  })

  it('loads active sessions', async () => {
    vi.mocked(http.get).mockResolvedValue({ data: { data: [] } })
    await listSessions()
    expect(http.get).toHaveBeenCalledWith('/users/sessions')
  })

  it('updates display name', async () => {
    vi.mocked(http.patch).mockResolvedValue({ data: { data: { id: 1, email: 'a@example.com', displayName: 'B' } } })
    await updateProfile({ displayName: 'B' })
    expect(http.patch).toHaveBeenCalledWith('/users/me', { displayName: 'B' })
  })

  it('revokes one session', async () => {
    vi.mocked(http.delete).mockResolvedValue({ data: null })
    await revokeSession(9)
    expect(http.delete).toHaveBeenCalledWith('/users/sessions/9')
  })
})
