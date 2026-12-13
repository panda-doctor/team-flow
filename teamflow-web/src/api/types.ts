/** 与后端 ApiResponse / PageResponse 对齐的接口类型定义。 */
export interface ApiEnvelope<T> {
  code: string
  message: string
  data: T
  timestamp: string
  traceId: string
}

export interface PageData<T> {
  items: T[]
  page: number
  size: number
  total: number
  totalPages: number
}

export interface CurrentUser {
  id: number
  email: string
  displayName: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface AuthResponse {
  accessToken: string
  expiresIn: number
  user: CurrentUser
}

export interface RegisterRequest {
  email: string
  password: string
  displayName: string
}
