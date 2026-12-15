import { beforeEach, describe, expect, it, vi, type Mock } from 'vitest'

vi.mock('axios', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}))

import axios from 'axios'
import {
  applySession,
  clearSession,
  getAccessToken,
  onSessionExpired,
  refreshSession,
  subscribeSession,
} from './session'

const axiosMock = axios as unknown as { get: Mock; post: Mock }
const user = { id: 2, email: 'bob@example.com', displayName: 'Bob' }

describe('session coordinator', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    clearSession()
    axiosMock.get.mockResolvedValue({ data: {} })
  })

  it('shares one refresh request between concurrent callers', async () => {
    let resolveRefresh: ((value: unknown) => void) | undefined
    axiosMock.post.mockReturnValue(new Promise((resolve) => {
      resolveRefresh = resolve
    }))
    const changes = vi.fn()
    const off = subscribeSession(changes)

    const first = refreshSession()
    const second = refreshSession()

    expect(second).toBe(first)
    expect(axiosMock.get).toHaveBeenCalledTimes(1)
    resolveRefresh?.({ data: { data: { accessToken: 'token-2', user } } })
    await expect(first).resolves.toEqual({ token: 'token-2', user })
    expect(axiosMock.post).toHaveBeenCalledTimes(1)
    expect(getAccessToken()).toBe('token-2')
    expect(changes).toHaveBeenCalledWith({ token: 'token-2', user })
    off()
  })

  it('clears the session and notifies expiry when refresh fails', async () => {
    applySession('token-old', user)
    axiosMock.post.mockRejectedValue(new Error('refresh failed'))
    const expired = vi.fn()
    const off = onSessionExpired(expired)

    await expect(refreshSession()).resolves.toBeNull()

    expect(getAccessToken()).toBeNull()
    expect(expired).toHaveBeenCalledTimes(1)
    off()
  })

  it('broadcasts explicit session changes and clears', () => {
    const changes = vi.fn()
    const off = subscribeSession(changes)

    applySession('token-a', user)
    clearSession()

    expect(changes).toHaveBeenNthCalledWith(1, { token: 'token-a', user })
    expect(changes).toHaveBeenNthCalledWith(2, null)
    off()
  })
})
