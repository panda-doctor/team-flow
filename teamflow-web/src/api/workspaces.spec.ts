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
import {
  acceptInvitation,
  canManage,
  canManageProjects,
  changeMemberRole,
  createInvitation,
  createWorkspace,
  deleteWorkspace,
  getWorkspace,
  isOwner,
  listInvitations,
  listMembers,
  listWorkspaces,
  removeMember,
  revokeInvitation,
  transferOwnership,
  updateWorkspace,
} from './workspaces'

describe('workspaces api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
    vi.mocked(http.post).mockReset()
    vi.mocked(http.put).mockReset()
    vi.mocked(http.patch).mockReset()
    vi.mocked(http.delete).mockReset()
  })

  it('covers workspace CRUD endpoints', async () => {
    vi.mocked(http.get).mockResolvedValue({ data: { data: [] } })
    vi.mocked(http.post).mockResolvedValue({ data: { data: { id: 7 } } })
    vi.mocked(http.put).mockResolvedValue({ data: { data: { id: 7 } } })
    vi.mocked(http.delete).mockResolvedValue({ data: null })

    await listWorkspaces()
    await createWorkspace({ name: 'Alpha' })
    await getWorkspace(7)
    await updateWorkspace(7, { name: 'Beta' })
    await deleteWorkspace(7)

    expect(http.get).toHaveBeenNthCalledWith(1, '/workspaces')
    expect(http.post).toHaveBeenCalledWith('/workspaces', { name: 'Alpha' })
    expect(http.get).toHaveBeenNthCalledWith(2, '/workspaces/7')
    expect(http.put).toHaveBeenCalledWith('/workspaces/7', { name: 'Beta' })
    expect(http.delete).toHaveBeenCalledWith('/workspaces/7')
  })

  it('covers members, ownership, and invitations endpoints', async () => {
    const response = { data: { data: { id: 1 } } }
    vi.mocked(http.get).mockResolvedValue(response)
    vi.mocked(http.post).mockResolvedValue(response)
    vi.mocked(http.patch).mockResolvedValue(response)
    vi.mocked(http.delete).mockResolvedValue({ data: null })

    await listMembers(7)
    await changeMemberRole(7, 9, 'ADMIN')
    await removeMember(7, 9)
    await transferOwnership(7, 9)
    await listInvitations(7)
    await createInvitation(7, { email: 'bob@example.com', role: 'MEMBER' })
    await revokeInvitation(7, 3)

    expect(http.get).toHaveBeenNthCalledWith(1, '/workspaces/7/members')
    expect(http.patch).toHaveBeenCalledWith('/workspaces/7/members/9', { role: 'ADMIN' })
    expect(http.delete).toHaveBeenCalledWith('/workspaces/7/members/9')
    expect(http.post).toHaveBeenCalledWith('/workspaces/7/transfer-ownership', { userId: 9 })
    expect(http.get).toHaveBeenNthCalledWith(2, '/workspaces/7/invitations')
    expect(http.post).toHaveBeenCalledWith('/workspaces/7/invitations',
      { email: 'bob@example.com', role: 'MEMBER' })
    expect(http.delete).toHaveBeenCalledWith('/workspaces/7/invitations/3')
  })

  it('accepts invitation with body token and exposes role helpers', async () => {
    vi.mocked(http.post).mockResolvedValue({ data: { data: { id: 7, role: 'MEMBER' } } })

    const workspace = await acceptInvitation('raw-token')

    expect(http.post).toHaveBeenCalledWith('/invitations/accept', { token: 'raw-token' })
    expect(workspace.id).toBe(7)
    expect(canManage('OWNER')).toBe(true)
    expect(canManage('MANAGER')).toBe(false)
    expect(isOwner('OWNER')).toBe(true)
    expect(canManageProjects('MANAGER')).toBe(true)
    expect(canManageProjects('VIEWER')).toBe(false)
  })
})
