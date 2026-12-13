/** 项目接口封装，契约见 docs/API.md 第 4 节。 */
import { http } from './http'
import type { ApiEnvelope, PageData } from './types'

export type ProjectStatus = 'ACTIVE' | 'ARCHIVED'

export interface Project {
  id: number
  workspaceId: number
  name: string
  description: string | null
  status: ProjectStatus
  ownerId: number | null
  createdBy: number
  createdAt: string
  updatedAt: string
}

export interface ProjectQuery {
  page?: number
  size?: number
  sort?: string
  status?: ProjectStatus
}

export async function listProjects(workspaceId: number, query: ProjectQuery = {}): Promise<PageData<Project>> {
  const response = await http.get<ApiEnvelope<PageData<Project>>>(`/workspaces/${workspaceId}/projects`, {
    params: query,
  })
  return response.data.data
}

export async function createProject(workspaceId: number,
                                    payload: { name: string; description?: string; status?: ProjectStatus }): Promise<Project> {
  const response = await http.post<ApiEnvelope<Project>>(`/workspaces/${workspaceId}/projects`, payload)
  return response.data.data
}

export async function getProject(workspaceId: number, projectId: number): Promise<Project> {
  const response = await http.get<ApiEnvelope<Project>>(`/workspaces/${workspaceId}/projects/${projectId}`)
  return response.data.data
}

export async function updateProject(workspaceId: number, projectId: number,
                                    payload: { name: string; description?: string; status: ProjectStatus }): Promise<Project> {
  const response = await http.put<ApiEnvelope<Project>>(`/workspaces/${workspaceId}/projects/${projectId}`, payload)
  return response.data.data
}

export async function deleteProject(workspaceId: number, projectId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/projects/${projectId}`)
}
