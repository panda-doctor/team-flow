import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/stores/auth'

describe('auth store', () => {
  beforeEach(() => {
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
})
