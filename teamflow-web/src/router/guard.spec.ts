import { beforeEach, describe, expect, it, vi } from 'vitest'

const authMock = vi.hoisted(() => ({
  bootstrap: vi.fn(async () => undefined),
  isAuthenticated: false,
}))

vi.mock('@/stores/auth', () => ({
  useAuthStore: () => authMock,
}))

import router from './index'

describe('router auth guard', () => {
  beforeEach(() => {
    authMock.bootstrap.mockClear()
  })

  it('redirects unauthenticated protected navigation to login with redirect query', async () => {
    authMock.isAuthenticated = false

    await router.push('/workspaces')

    expect(authMock.bootstrap).toHaveBeenCalled()
    expect(router.currentRoute.value.name).toBe('login')
    expect(router.currentRoute.value.query.redirect).toBe('/workspaces')
  })

  it('keeps authenticated users out of the login page', async () => {
    authMock.isAuthenticated = true

    await router.push('/login')

    expect(router.currentRoute.value.name).toBe('workspaces')
  })

  it('allows unauthenticated visitors to open the public welcome page', async () => {
    authMock.isAuthenticated = false

    await router.push('/welcome')

    expect(router.currentRoute.value.name).toBe('welcome')
    expect(router.currentRoute.value.meta.public).toBe(true)
    expect(router.currentRoute.value.meta.standalone).toBe(true)
  })

  it('allows authenticated users to browse the welcome page without redirecting', async () => {
    authMock.isAuthenticated = true

    await router.push('/welcome')

    expect(router.currentRoute.value.name).toBe('welcome')
  })

  it('resolves the root entry to the welcome page for unauthenticated visitors', async () => {
    authMock.isAuthenticated = false

    await router.push('/')

    expect(router.currentRoute.value.name).toBe('welcome')
    expect(router.currentRoute.value.fullPath).toBe('/welcome')
  })

  it('resolves the root entry to the workspace dashboard for authenticated users', async () => {
    authMock.isAuthenticated = true

    await router.push('/')

    expect(router.currentRoute.value.name).toBe('workspaces')
  })
})
