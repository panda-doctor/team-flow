/** 工作区、成员与邀请接口封装；路径与 docs/API.md 第 3 节一致。 */
import { http } from './http'
import type { ApiEnvelope } from './types'

export type WorkspaceRole = 'OWNER' | 'ADMIN' | 'MANAGER' | 'MEMBER' | 'VIEWER'

export interface Workspace {
  id: number
  name: string
  description: string | null
  ownerId: number
  role: WorkspaceRole
  createdAt: string
}

export interface Member {
  userId: number
  email: string
  displayName: string
  role: WorkspaceRole
  joinedAt: string
}

export interface Invitation {
  id: number
  email: string
  role: WorkspaceRole
  status: 'PENDING' | 'ACCEPTED' | 'REVOKED' | 'EXPIRED'
  expiresAt: string
  createdAt: string
}

export interface InvitationCreated {
  id: number
  email: string
  role: WorkspaceRole
  expiresAt: string
  token: string
}

export async function listWorkspaces(): Promise<Workspace[]> {
  const response = await http.get<ApiEnvelope<Workspace[]>>('/workspaces')
  return response.data.data
}

export async function createWorkspace(payload: { name: string; description?: string }): Promise<Workspace> {
  const response = await http.post<ApiEnvelope<Workspace>>('/workspaces', payload)
  return response.data.data
}

export async function getWorkspace(workspaceId: number): Promise<Workspace> {
  const response = await http.get<ApiEnvelope<Workspace>>(`/workspaces/${workspaceId}`)
  return response.data.data
}

export async function updateWorkspace(workspaceId: number,
                                      payload: { name: string; description?: string }): Promise<Workspace> {
  const response = await http.put<ApiEnvelope<Workspace>>(`/workspaces/${workspaceId}`, payload)
  return response.data.data
}

export async function deleteWorkspace(workspaceId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}`)
}

export async function listMembers(workspaceId: number): Promise<Member[]> {
  const response = await http.get<ApiEnvelope<Member[]>>(`/workspaces/${workspaceId}/members`)
  return response.data.data
}

export async function changeMemberRole(workspaceId: number, userId: number,
                                       role: WorkspaceRole): Promise<Member> {
  const response = await http.patch<ApiEnvelope<Member>>(
    `/workspaces/${workspaceId}/members/${userId}`, { role })
  return response.data.data
}

export async function removeMember(workspaceId: number, userId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/members/${userId}`)
}

export async function transferOwnership(workspaceId: number, userId: number): Promise<Workspace> {
  const response = await http.post<ApiEnvelope<Workspace>>(
    `/workspaces/${workspaceId}/transfer-ownership`, { userId })
  return response.data.data
}

export async function listInvitations(workspaceId: number): Promise<Invitation[]> {
  const response = await http.get<ApiEnvelope<Invitation[]>>(`/workspaces/${workspaceId}/invitations`)
  return response.data.data
}

export async function createInvitation(workspaceId: number,
                                       payload: { email: string; role: WorkspaceRole }): Promise<InvitationCreated> {
  const response = await http.post<ApiEnvelope<InvitationCreated>>(
    `/workspaces/${workspaceId}/invitations`, payload)
  return response.data.data
}

export async function revokeInvitation(workspaceId: number, invitationId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/invitations/${invitationId}`)
}

export async function acceptInvitation(token: string): Promise<Workspace> {
  const response = await http.post<ApiEnvelope<Workspace>>('/invitations/accept', { token })
  return response.data.data
}

export function canManage(role: WorkspaceRole | undefined): boolean {
  return role === 'OWNER' || role === 'ADMIN'
}

export function isOwner(role: WorkspaceRole | undefined): boolean {
  return role === 'OWNER'
}

/** 项目管理权限：OWNER / ADMIN / MANAGER；MEMBER 与 VIEWER 只读。 */
export function canManageProjects(role: WorkspaceRole | undefined): boolean {
  return role === 'OWNER' || role === 'ADMIN' || role === 'MANAGER'
}
