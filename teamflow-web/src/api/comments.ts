/** 任务评论接口，契约见 docs/API.md 第 6 节。 */
import { http } from './http'
import type { ApiEnvelope, PageData } from './types'

export interface Comment {
  id: number
  authorId: number
  content: string
  deleted: boolean
  createdAt: string
}

export async function listComments(workspaceId: number, taskId: number,
                                   page = 0, size = 100): Promise<PageData<Comment>> {
  const response = await http.get<ApiEnvelope<PageData<Comment>>>(
    `/workspaces/${workspaceId}/tasks/${taskId}/comments`, { params: { page, size } })
  return response.data.data
}

export async function createComment(workspaceId: number, taskId: number, content: string): Promise<Comment> {
  const response = await http.post<ApiEnvelope<Comment>>(
    `/workspaces/${workspaceId}/tasks/${taskId}/comments`, { content })
  return response.data.data
}

export async function deleteComment(workspaceId: number, taskId: number, commentId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/tasks/${taskId}/comments/${commentId}`)
}
