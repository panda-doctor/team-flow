/** 任务与看板接口封装，契约见 docs/API.md 第 5 节。 */
import { http } from './http'
import type { ApiEnvelope, PageData } from './types'

export type TaskStatus = 'TODO' | 'IN_PROGRESS' | 'BLOCKED' | 'DONE' | 'CANCELLED'
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'

export interface Task {
  id: number
  workspaceId: number
  projectId: number
  title: string
  description: string | null
  status: TaskStatus
  priority: TaskPriority
  assigneeId: number | null
  dueDate: string | null
  position: number
  version: number
  createdBy: number
  createdAt: string
  updatedAt: string
}

export interface TaskHistory {
  id: number
  operatorId: number
  oldStatus: TaskStatus | null
  newStatus: TaskStatus | null
  remark: string | null
  createdAt: string
}

export interface TaskQuery {
  page?: number
  size?: number
  sort?: string
  status?: TaskStatus
  priority?: TaskPriority
  assigneeId?: number
}

export async function listTasks(workspaceId: number, projectId: number,
                                query: TaskQuery = {}): Promise<PageData<Task>> {
  const response = await http.get<ApiEnvelope<PageData<Task>>>(
    `/workspaces/${workspaceId}/projects/${projectId}/tasks`, { params: query })
  return response.data.data
}

export async function createTask(workspaceId: number, projectId: number, payload: {
  title: string
  description?: string
  priority?: TaskPriority
  assigneeId?: number | null
  dueDate?: string | null
}): Promise<Task> {
  const response = await http.post<ApiEnvelope<Task>>(
    `/workspaces/${workspaceId}/projects/${projectId}/tasks`, payload)
  return response.data.data
}

export async function updateTask(workspaceId: number, taskId: number, payload: {
  title: string
  description?: string
  priority?: TaskPriority
  assigneeId?: number | null
  dueDate?: string | null
  version: number
}): Promise<Task> {
  const response = await http.put<ApiEnvelope<Task>>(`/workspaces/${workspaceId}/tasks/${taskId}`, payload)
  return response.data.data
}

export async function moveTask(workspaceId: number, taskId: number,
                               payload: { targetStatus: TaskStatus; targetPosition: number; version: number }): Promise<Task> {
  const response = await http.patch<ApiEnvelope<Task>>(
    `/workspaces/${workspaceId}/tasks/${taskId}/move`, payload)
  return response.data.data
}

export async function deleteTask(workspaceId: number, taskId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/tasks/${taskId}`)
}

export async function listTaskHistory(workspaceId: number, taskId: number): Promise<TaskHistory[]> {
  const response = await http.get<ApiEnvelope<TaskHistory[]>>(
    `/workspaces/${workspaceId}/tasks/${taskId}/history`)
  return response.data.data
}
