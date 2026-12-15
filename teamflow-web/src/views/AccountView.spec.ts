import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, shallowMount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), error: vi.fn(), warning: vi.fn(), info: vi.fn() },
  ElMessageBox: { confirm: vi.fn() },
}))

vi.mock('@/api/users', () => ({
  getMe: vi.fn(),
  listSessions: vi.fn(),
  updateProfile: vi.fn(),
  revokeSession: vi.fn(),
}))

import AccountView from './AccountView.vue'
import { useAuthStore } from '@/stores/auth'
import { getMe, listSessions } from '@/api/users'
import { clearSession } from '@/api/session'

describe('AccountView', () => {
  beforeEach(() => {
    clearSession()
    vi.mocked(getMe).mockReset()
    vi.mocked(listSessions).mockReset()
    setActivePinia(createPinia())
  })

  it('loads profile and login sessions on mount', async () => {
    const user = { id: 1, email: 'alice@example.com', displayName: 'Alice' }
    vi.mocked(getMe).mockResolvedValue(user)
    vi.mocked(listSessions).mockResolvedValue([{
      id: 9,
      userAgent: 'Playwright Chromium',
      ipAddress: '127.0.0.1',
      createdAt: '2026-12-14T00:00:00Z',
      lastUsedAt: null,
    }])
    const auth = useAuthStore()
    auth.applySession('token-1', user)

    const wrapper = shallowMount(AccountView, {
      global: {
        directives: { loading: {} },
        stubs: {
          'el-table': true,
          'el-table-column': true,
          'el-card': true,
          'el-form': true,
          'el-form-item': true,
          'el-input': true,
          'el-button': true,
          'el-empty': true,
        },
      },
    })
    await flushPromises()

    expect(getMe).toHaveBeenCalledTimes(1)
    expect(listSessions).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('账号与安全')
  })
})
