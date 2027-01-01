import type { UserRole } from '../session/user'
import { api } from './client'

/** Yöneticinin listesindeki kullanıcı. */
export interface UserSummary {
  id: number
  fullName: string
  email: string
  role: UserRole
  /** Askıdayken de değişmez. */
  status: 'UNVERIFIED' | 'ACTIVE' | 'PASSIVE'
  /** Askıda değilse `null`. */
  suspendedAt: string | null
  /** Onaylı işletmesi olan sahip mi. */
  businessApproved: boolean
}

/** İki işlem de kullanıcının son hâlini döndürür; yeniden gönderilirse bir şey değişmez. */
export const suspendUser = (id: number) => api.post<UserSummary>(`/api/admin/users/${id}/suspend`)

export const reactivateUser = (id: number) => api.post<UserSummary>(`/api/admin/users/${id}/reactivate`)
