import type { SessionUser } from '../session/user'
import { api } from './client'

export const loadAccount = () => api.get<SessionUser>('/api/account')

export const changeName = (fullName: string) => api.put<SessionUser>('/api/account/name', { fullName })

/** Numara "+90" ile başlar. */
export const changePhone = (phone: string) => api.put<SessionUser>('/api/account/phone', { phone })

export const changePassword = (currentPassword: string, newPassword: string) =>
  api.put<void>('/api/account/password', { currentPassword, newPassword })
