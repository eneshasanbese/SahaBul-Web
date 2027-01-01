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

/** Parola sıfırlama kodu ister. E-posta kayıtlı olmasa da başarılı döner (FR-05). */
export const requestPasswordReset = (email: string) => api.post<void>('/api/auth/password-reset', { email })

export const verifyPasswordReset = (email: string, code: string) =>
  api.post<void>('/api/auth/password-reset/verify', { email, code })

/** Parolayı değiştirir; açık oturumların hepsi kapanır. */
export const confirmPasswordReset = (email: string, code: string, password: string) =>
  api.post<void>('/api/auth/password-reset/confirm', { email, code, password })
