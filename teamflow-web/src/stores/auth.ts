/** 认证状态：Access Token 与当前用户仅存内存，登出或刷新失败即清空。 */
import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { http, setAccessToken } from '@/api/http'
import type { ApiEnvelope, AuthResponse, CurrentUser, LoginRequest, RegisterRequest } from '@/api/types'

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null)
  const currentUser = ref<CurrentUser | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)
  const initialized = ref(false)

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
      const response = await http.post<ApiEnvelope<AuthResponse>>('/auth/login', payload)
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

  /** 注册成功后自动登录，减少一次手动操作。 */
  async function register(payload: RegisterRequest): Promise<void> {
    loading.value = true
    error.value = null
    try {
      await http.post('/auth/register', payload)
      await login({ email: payload.email, password: payload.password })
    } catch (cause) {
      error.value = '注册失败，邮箱可能已被使用或密码不符合要求'
      throw cause
    } finally {
      loading.value = false
    }
  }

  /**
   * 页面刷新后 Access Token 已丢失（只存内存），用 HttpOnly Refresh Cookie 换取新令牌。
   * 先取 CSRF Token，否则 refresh/logout 会被 403 拒绝。
   */
  async function bootstrap(): Promise<void> {
    if (initialized.value) {
      return
    }
    try {
      await http.get('/auth/csrf')
      const response = await http.post<ApiEnvelope<AuthResponse>>('/auth/refresh', {})
      applySession(response.data.data.accessToken, response.data.data.user)
    } catch {
      clear()
    } finally {
      initialized.value = true
    }
  }

  /** 强制用 Refresh Cookie 换新 Access Token；供 WebSocket 会话过期后静默续期。 */
  async function refreshSession(): Promise<void> {
    try {
      await http.get('/auth/csrf')
      const response = await http.post<ApiEnvelope<AuthResponse>>('/auth/refresh', {})
      applySession(response.data.data.accessToken, response.data.data.user)
    } catch {
      clear()
    }
  }

  return {
    accessToken,
    currentUser,
    loading,
    error,
    initialized,
    isAuthenticated,
    applySession,
    clear,
    login,
    logout,
    register,
    bootstrap,
    refreshSession,
  }
})
