import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { http, setAccessToken } from '@/api/http'
import type { ApiEnvelope, CurrentUser, LoginRequest, LoginResponse } from '@/api/types'

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null)
  const currentUser = ref<CurrentUser | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)

  const isAuthenticated = computed(() => accessToken.value !== null)

  function applySession(token: string, user: CurrentUser): void {
    accessToken.value = token
    currentUser.value = user
    setAccessToken(token)
  }

  function clear(): void {
    accessToken.value = null
    currentUser.value = null
    setAccessToken(null)
  }

  async function login(payload: LoginRequest): Promise<void> {
    loading.value = true
    error.value = null
    try {
      const response = await http.post<ApiEnvelope<LoginResponse>>('/auth/login', payload)
      applySession(response.data.data.accessToken, response.data.data.user)
    } catch (cause) {
      error.value = '登录失败，请检查邮箱与密码'
      throw cause
    } finally {
      loading.value = false
    }
  }

  async function logout(): Promise<void> {
    try {
      await http.post('/auth/logout')
    } finally {
      clear()
    }
  }

  return {
    accessToken,
    currentUser,
    loading,
    error,
    isAuthenticated,
    applySession,
    clear,
    login,
    logout,
  }
})
