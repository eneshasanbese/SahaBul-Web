import type { SessionUser, UserRole } from '../session/user'
import { api } from './client'

export interface Registration {
  role: UserRole
  fullName: string
  email: string
  /** "+90" ile başlar. */
  phone: string
  password: string
}

/** Açılan oturum: sonraki isteklerin anahtarı ve oturumun sahibi. */
export interface OpenedSession {
  token: string
  account: SessionUser
}

export const login = (email: string, password: string) =>
  api.post<OpenedSession>('/api/auth/login', { email, password })

/** Kod gönderir. Aynı bilgilerle yeniden çağrılınca yeni kod gönderir. */
export const register = (registration: Registration) =>
  api.post<{ resendAfterSeconds: number }>('/api/auth/register', registration)

export const verifyRegistration = (email: string, code: string, password: string) =>
  api.post<OpenedSession>('/api/auth/register/verify', { email, code, password })
