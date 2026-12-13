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

export interface LoginResponse {
  accessToken: string
  user: CurrentUser
}
