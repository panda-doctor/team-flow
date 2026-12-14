/** 文档中心与检索接口，契约见 docs/API.md 第 7 节。 */
import { http } from './http'
import type { ApiEnvelope, PageData } from './types'

export interface DocumentItem {
  id: number
  workspaceId: number
  title: string
  contentMd: string
  createdBy: number
  updatedBy: number
  createdAt: string
  updatedAt: string
  version: number
}

/** 列表/搜索只返回摘要，正文通过详情接口按需加载。 */
export interface DocumentSummary {
  id: number
  workspaceId: number
  title: string
  summary: string
  createdBy: number
  updatedBy: number
  createdAt: string
  updatedAt: string
  version: number
}

export async function listDocuments(workspaceId: number, page = 0, size = 20): Promise<PageData<DocumentSummary>> {
  const response = await http.get<ApiEnvelope<PageData<DocumentSummary>>>(`/workspaces/${workspaceId}/documents`, {
    params: { page, size },
  })
  return response.data.data
}

export async function createDocument(workspaceId: number,
                                     payload: { title: string; contentMd?: string }): Promise<DocumentItem> {
  const response = await http.post<ApiEnvelope<DocumentItem>>(`/workspaces/${workspaceId}/documents`, payload)
  return response.data.data
}

export async function updateDocument(workspaceId: number, documentId: number,
                                     payload: { title: string; contentMd?: string; version: number }): Promise<DocumentItem> {
  const response = await http.put<ApiEnvelope<DocumentItem>>(
    `/workspaces/${workspaceId}/documents/${documentId}`, payload)
  return response.data.data
}

export async function getDocument(workspaceId: number, documentId: number): Promise<DocumentItem> {
  const response = await http.get<ApiEnvelope<DocumentItem>>(
    `/workspaces/${workspaceId}/documents/${documentId}`)
  return response.data.data
}

export async function deleteDocument(workspaceId: number, documentId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/documents/${documentId}`)
}

export async function searchDocuments(workspaceId: number, q: string,
                                      page = 0, size = 20): Promise<PageData<DocumentSummary>> {
  const response = await http.get<ApiEnvelope<PageData<DocumentSummary>>>(
    `/workspaces/${workspaceId}/documents/search`, { params: { q, page, size } })
  return response.data.data
}

export async function listTaskDocuments(workspaceId: number, taskId: number): Promise<DocumentItem[]> {
  const response = await http.get<ApiEnvelope<DocumentItem[]>>(
    `/workspaces/${workspaceId}/tasks/${taskId}/documents`)
  return response.data.data
}

export async function linkTaskDocument(workspaceId: number, taskId: number, documentId: number): Promise<void> {
  await http.post(`/workspaces/${workspaceId}/tasks/${taskId}/documents/${documentId}`)
}

export async function unlinkTaskDocument(workspaceId: number, taskId: number, documentId: number): Promise<void> {
  await http.delete(`/workspaces/${workspaceId}/tasks/${taskId}/documents/${documentId}`)
}
