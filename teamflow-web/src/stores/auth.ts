/** 认证状态：Pinia 只镜像 session 模块；Access Token 只存内存，登出或刷新失败即清空。 */
import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { http } from '@/api/http'
import { apiErrorMessage } from '@/api/errors'
import {
  applySession as publishSession,
  clearSession as clearPublishedSession,
  getSession,
  refreshSession as refreshAccessToken,
  subscribeSession,
} from '@/api/session'
import type { ApiEnvelope, AuthResponse, CurrentUser, LoginRequest, RegisterRequest } from '@/api/types'

export const useAuthStore = defineStore('auth', () => {
  const session = ref(getSession())
  subscribeSession((next) => {
    session.value = next
  })
  const accessToken = computed(() => session.value?.token ?? null)
  const currentUser = computed<CurrentUser | null>(() => session.value?.user ?? null)
  const loading = ref(false)
  const error = ref<string | null>(null)
  const initialized = ref(false)

  const isAuthenticated = computed(() => accessToken.value !== null)

  function applySession(token: string, user: CurrentUser): void {
    publishSession(token, user)
  }

  function clear(): void {
    clearPublishedSession()
  }

  async function login(payload: LoginRequest): Promise<void> {
    loading.value = true
    error.value = null
    try {
      const response = await http.post<ApiEnvelope<AuthResponse>>('/auth/login', payload)
      publishSession(response.data.data.accessToken, response.data.data.user)
    } catch (cause) {
      error.value = apiErrorMessage(cause, '登录失败，请检查邮箱与密码')
      throw cause
    } finally {
      loading.value = false
    }
  }

  async function logout(): Promise<void> {
    try {
      await http.post('/auth/logout')
    } finally {
      clearPublishedSession()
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
      error.value = apiErrorMessage(cause, '注册失败，邮箱可能已被使用或密码不符合要求')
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
      await refreshAccessToken()
    } finally {
      initialized.value = true
    }
  }

  /** 强制用 Refresh Cookie 换新 Access Token；供 WebSocket 会话过期后静默续期。 */
  async function refreshSession(): Promise<void> {
    await refreshAccessToken()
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
