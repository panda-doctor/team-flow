import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

interface Subscription {
  destination: string
  callback: (message: { body: string }) => void
  unsubscribed: boolean
}

interface MockClient {
  options: { brokerURL?: string; reconnectDelay?: number }
  active: boolean
  connected: boolean
  connectHeaders: Record<string, string>
  beforeConnect?: () => void
  onConnect?: () => void
  onWebSocketClose?: (event: { code: number }) => void
  onStompError?: () => void
  activationCount: number
  deactivationCount: number
  subscriptions: Subscription[]
  activate: () => void
  deactivate: () => Promise<void>
  subscribe: (destination: string, callback: (message: { body: string }) => void) => { unsubscribe: () => void }
}

const clients = vi.hoisted(() => [] as MockClient[])

vi.mock('@stomp/stompjs', () => {
  class Client {
    options: { brokerURL?: string; reconnectDelay?: number }
    active = false
    connected = false
    connectHeaders: Record<string, string> = {}
    beforeConnect?: () => void
    onConnect?: () => void
    onWebSocketClose?: (event: { code: number }) => void
    onStompError?: () => void
    activationCount = 0
    deactivationCount = 0
    subscriptions: Subscription[] = []

    constructor(options: { brokerURL?: string; reconnectDelay?: number }) {
      this.options = options
      clients.push(this as unknown as MockClient)
    }

    activate = (): void => {
      this.active = true
      this.connected = true
      this.activationCount++
      this.beforeConnect?.()
      this.onConnect?.()
    }

    deactivate = async (): Promise<void> => {
      this.active = false
      this.connected = false
      this.deactivationCount++
    }

    subscribe = (destination: string, callback: (message: { body: string }) => void) => {
      const subscription: Subscription = { destination, callback, unsubscribed: false }
      this.subscriptions.push(subscription)
      return {
        unsubscribe: () => {
          subscription.unsubscribed = true
        },
      }
    }
  }
  return { Client }
})

import {
  connectRealtime,
  disconnectRealtime,
  onTaskEvent,
  setRealtimeWorkspace,
} from './stomp'

describe('stomp client lifecycle', () => {
  beforeEach(() => {
    clients.length = 0
  })

  afterEach(() => {
    disconnectRealtime()
    clients.length = 0
  })

  it('connects with the token, subscribes to workspace channels, and dispatches events', () => {
    connectRealtime('token-1', 5)
    const client = clients[0]!

    expect(client.options.brokerURL).toContain('/ws')
    expect(client.connectHeaders.Authorization).toBe('Bearer token-1')
    expect(client.subscriptions.map((item) => item.destination)).toEqual([
      '/user/queue/notifications',
      '/topic/workspaces/5/tasks',
      '/topic/workspaces/5/comments',
      '/topic/workspaces/5/documents',
    ])

    const handler = vi.fn()
    const off = onTaskEvent(handler)
    const taskSubscription = client.subscriptions[1]!
    taskSubscription.callback({ body: '{"type":"TASK_CREATED"}' })
    expect(handler).toHaveBeenCalledWith({ type: 'TASK_CREATED' })
    off()
  })

  it('rebuilds the connection with the new token after auth refresh and resubscribes on workspace switch', async () => {
    connectRealtime('token-1', 5)
    const client = clients[0]!
    connectRealtime('token-2', 5)

    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(client.deactivationCount).toBe(1)
    expect(client.activationCount).toBe(2)
    expect(client.connectHeaders.Authorization).toBe('Bearer token-2')

    setRealtimeWorkspace(9)
    expect(client.subscriptions.some((item) => item.destination === '/topic/workspaces/9/tasks')).toBe(true)
  })

  it('calls the unauthorized handler when the server closes with policy violation 1008', () => {
    const unauthorized = vi.fn()
    connectRealtime('token-1', 5, unauthorized)
    const client = clients[0]!

    client.onWebSocketClose?.({ code: 1008 })

    expect(unauthorized).toHaveBeenCalledTimes(1)
  })
})
