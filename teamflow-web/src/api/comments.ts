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

/** 评论抽屉需要完整讨论：按 100/页拉取，最多 50 页，避免长讨论被静默截断。 */
export async function listAllComments(workspaceId: number, taskId: number): Promise<Comment[]> {
  const pageSize = 100
  const collected: Comment[] = []
  for (let page = 0; page < 50; page++) {
    const data = await listComments(workspaceId, taskId, page, pageSize)
    collected.push(...data.items)
    if (data.items.length === 0 || collected.length >= data.total) {
      break
    }
  }
  return collected
}

export async function deleteComment(workspaceId: number, taskId: number, commentId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/tasks/${taskId}/comments/${commentId}`)
}
