import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/http', () => ({
  http: { post: vi.fn(), get: vi.fn() },
}))

import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/stores/auth'
import { applySession as applyExternalSession, clearSession } from '@/api/session'
import { http } from '@/api/http'

describe('auth store', () => {
  beforeEach(() => {
    clearSession()
    vi.mocked(http.post).mockReset()
    setActivePinia(createPinia())
  })

  it('starts unauthenticated', () => {
    const auth = useAuthStore()
    expect(auth.isAuthenticated).toBe(false)
    expect(auth.currentUser).toBeNull()
  })

  it('applies and clears a session', () => {
    const auth = useAuthStore()

    auth.applySession('token-1', { id: 1, email: 'alice@example.com', displayName: 'Alice' })
    expect(auth.isAuthenticated).toBe(true)
    expect(auth.currentUser?.email).toBe('alice@example.com')

    auth.clear()
    expect(auth.isAuthenticated).toBe(false)
    expect(auth.accessToken).toBeNull()
  })

  it('mirrors session changes from the shared coordinator', () => {
    const auth = useAuthStore()
    const user = { id: 2, email: 'bob@example.com', displayName: 'Bob' }

    applyExternalSession('token-2', user)
    expect(auth.isAuthenticated).toBe(true)
    expect(auth.accessToken).toBe('token-2')
    expect(auth.currentUser?.id).toBe(2)

    clearSession()
    expect(auth.isAuthenticated).toBe(false)
    expect(auth.currentUser).toBeNull()
  })

  it('logs in through the HTTP client and exposes the session user', async () => {
    const user = { id: 1, email: 'alice@example.com', displayName: 'Alice' }
    vi.mocked(http.post).mockResolvedValue({
      data: { data: { accessToken: 'token-1', expiresIn: 900, user } },
    })

    const auth = useAuthStore()
    await auth.login({ email: 'alice@example.com', password: 'Password123' })

    expect(http.post).toHaveBeenCalledWith('/auth/login', {
      email: 'alice@example.com',
      password: 'Password123',
    })
    expect(auth.isAuthenticated).toBe(true)
    expect(auth.currentUser?.displayName).toBe('Alice')
  })

  it('surfaces backend login errors', async () => {
    vi.mocked(http.post).mockRejectedValue({
      isAxiosError: true,
      response: { status: 401, data: { code: 'UNAUTHENTICATED', message: '邮箱或密码错误' } },
    })

    const auth = useAuthStore()
    await expect(auth.login({ email: 'alice@example.com', password: 'bad' })).rejects.toBeDefined()

    expect(auth.isAuthenticated).toBe(false)
    expect(auth.error).toBe('邮箱或密码错误')
  })

  it('clears the local session even when logout request fails', async () => {
    vi.mocked(http.post).mockRejectedValue(new Error('network'))
    const auth = useAuthStore()
    auth.applySession('token-1', { id: 1, email: 'alice@example.com', displayName: 'Alice' })

    await expect(auth.logout()).rejects.toBeDefined()

    expect(auth.isAuthenticated).toBe(false)
    expect(auth.accessToken).toBeNull()
  })
})
