/** 工作区审计日志查询 API 封装。 */
import { http } from './http'
import type { ApiEnvelope, PageData } from './types'

export interface AuditLogEntry {
  id: number
  actorId: number | null
  action: string
  resourceType: string
  resourceId: number | null
  changes: Record<string, unknown>
  traceId: string | null
  createdAt: string
}

export async function listAuditLogs(workspaceId: number, page: number,
                                    size: number): Promise<PageData<AuditLogEntry>> {
  const response = await http.get<ApiEnvelope<PageData<AuditLogEntry>>>(
    `/workspaces/${workspaceId}/audit-logs`, { params: { page, size } })
  return response.data.data
}
