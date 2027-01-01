import type { OpenedSession } from './auth'
import { api } from './client'

/** Kodu doğrulanan kişinin sıradaki adımı (FR-67): telefon ve parola, yalnız yeni parola veya giriş. */
export type InvitationStep = 'REGISTER' | 'SET_PASSWORD' | 'LOGIN'

/** Oyuncunun daveti kabul etmeden önce bitmesi gereken kaydı. */
export interface Blocker {
  type: 'HOLD' | 'BOOKING' | 'AD' | 'JOIN_REQUEST' | 'PARTICIPATION'
  businessName: string
  pitchName: string
  startsAt: string
}

export const verifyInvitation = (email: string, code: string) =>
  api.post<{ nextStep: InvitationStep }>('/api/invitations/verify', {
    email,
    code,
  })

/** Çalışan hesabını açar. Pasif hesapta telefon gönderilmez. */
export const acceptInvitation = (email: string, code: string, phone: string | null, password: string) =>
  api.post<OpenedSession>('/api/invitations/accept', {
    email,
    code,
    phone,
    password,
  })

/** Giriş yapmış oyuncuyu çalışan yapar; backend oturumlarının hepsini kapatır. */
export const acceptAsPlayer = (code: string) => api.post('/api/invitations/accept-as-player', { code })
