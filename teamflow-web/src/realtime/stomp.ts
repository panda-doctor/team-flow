/**
 * STOMP 实时连接：单例管理连接、重连、工作区订阅与用户通知队列。
 * WebSocket 只用于提示变化，数据事实仍以 REST 重新拉取为准。
 */
import { Client } from '@stomp/stompjs'

export type RealtimeStatus = 'idle' | 'connecting' | 'connected' | 'reconnecting' | 'error'
type Handler = (payload: Record<string, unknown>) => void

const handlers = {
  tasks: new Set<Handler>(),
  comments: new Set<Handler>(),
  notifications: new Set<Handler>(),
  documents: new Set<Handler>(),
}
const statusListeners = new Set<(status: RealtimeStatus) => void>()

let client: Client | null = null
let token = ''
let workspaceId: number | null = null
let subscriptions: { unsubscribe: () => void }[] = []
let status: RealtimeStatus = 'idle'
let unauthorizedHandler: (() => void) | null = null

function setStatus(next: RealtimeStatus): void {
  status = next
  statusListeners.forEach((listener) => listener(next))
}

export function currentRealtimeStatus(): RealtimeStatus {
  return status
}

export function onRealtimeStatus(listener: (status: RealtimeStatus) => void): () => void {
  statusListeners.add(listener)
  listener(status)
  return () => statusListeners.delete(listener)
}

export function onTaskEvent(handler: Handler): () => void {
  handlers.tasks.add(handler)
  return () => handlers.tasks.delete(handler)
}

export function onCommentEvent(handler: Handler): () => void {
  handlers.comments.add(handler)
  return () => handlers.comments.delete(handler)
}

export function onNotificationEvent(handler: Handler): () => void {
  handlers.notifications.add(handler)
  return () => handlers.notifications.delete(handler)
}

export function onDocumentEvent(handler: Handler): () => void {
  handlers.documents.add(handler)
  return () => handlers.documents.delete(handler)
}

function dispatch(target: Set<Handler>, body: string): void {
  let payload: Record<string, unknown>
  try {
    payload = JSON.parse(body) as Record<string, unknown>
  } catch {
    return
  }
  target.forEach((handler) => handler(payload))
}

function resubscribe(): void {
  subscriptions.forEach((subscription) => subscription.unsubscribe())
  subscriptions = []
  if (!client?.connected) {
    return
  }
  subscriptions.push(client.subscribe('/user/queue/notifications',
    (message) => dispatch(handlers.notifications, message.body)))
  if (workspaceId !== null) {
    subscriptions.push(client.subscribe(`/topic/workspaces/${workspaceId}/tasks`,
      (message) => dispatch(handlers.tasks, message.body)))
    subscriptions.push(client.subscribe(`/topic/workspaces/${workspaceId}/comments`,
      (message) => dispatch(handlers.comments, message.body)))
    subscriptions.push(client.subscribe(`/topic/workspaces/${workspaceId}/documents`,
      (message) => dispatch(handlers.documents, message.body)))
  }
}

export function connectRealtime(accessToken: string, nextWorkspaceId: number | null,
                                onUnauthorized?: () => void): void {
  workspaceId = nextWorkspaceId
  if (onUnauthorized) {
    unauthorizedHandler = onUnauthorized
  }

  if (client?.active) {
    if (token !== accessToken) {
      // Access Token 轮换后必须用新 Token 重建 STOMP 会话
      token = accessToken
      const activeClient = client
      void activeClient.deactivate().then(() => {
        if (client === activeClient) {
          client.activate()
        }
      })
    } else {
      resubscribe()
    }
    return
  }

  token = accessToken
  const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws'
  const instance = new Client({
    brokerURL: `${scheme}://${window.location.host}/ws`,
    reconnectDelay: 3000,
    heartbeatIncoming: 10_000,
    heartbeatOutgoing: 10_000,
  })
  // 每次连接/重连前都用当前 Token，避免持有过期凭据
  instance.beforeConnect = () => {
    instance.connectHeaders = { Authorization: `Bearer ${token}` }
  }
  instance.onConnect = () => {
    setStatus('connected')
    resubscribe()
  }
  instance.onWebSocketClose = (event) => {
    if (event.code === 1008) {
      // 服务端因成员移除或 Token 过期关闭会话，触发一次静默续期
      unauthorizedHandler?.()
    }
    setStatus(instance.active ? 'reconnecting' : 'idle')
  }
  instance.onStompError = () => setStatus('error')
  client = instance
  setStatus('connecting')
  instance.activate()
}

export function setRealtimeWorkspace(nextWorkspaceId: number | null): void {
  workspaceId = nextWorkspaceId
  resubscribe()
}

export function disconnectRealtime(): void {
  subscriptions.forEach((subscription) => subscription.unsubscribe())
  subscriptions = []
  if (client) {
    const activeClient = client
    client = null
    void activeClient.deactivate()
  }
  setStatus('idle')
}
