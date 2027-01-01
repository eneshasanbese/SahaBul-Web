import { api } from './client'

/** İşletmenin çalışanları ve davetleri (FR-13, FR-14). Her işlemin cevabı da kadronun son hâlidir. */
export interface Staff {
  /** Süren çalışanlar, işe giriş sırasıyla. */
  employees: Employee[]
  /** Yeniden eskiye. */
  invitations: StaffInvitation[]
}

export interface Employee {
  id: number
  fullName: string
  email: string
  startedAt: string
}

/** Birden çok kişiye giden davet. */
export interface StaffInvitation {
  id: number
  wantedCount: number
  acceptedCount: number
  status: 'OPEN' | 'FULL' | 'EXPIRED'
  expiresAt: string
  recipients: Recipient[]
}

/** Davet edilen kişi. */
export interface Recipient {
  id: number
  fullName: string
  email: string
  status: 'WAITING' | 'NOT_SENT' | 'LOCKED' | 'ACCEPTED' | 'CANCELLED' | 'EXPIRED' | 'FULL'
}

export interface NewInvitation {
  wantedCount: number
  people: { fullName: string; email: string }[]
}

export const loadStaff = () => api.get<Staff>('/api/business/staff')

/** Kaydeder ve her kişiye kod gönderir. */
export const invite = (invitation: NewInvitation) => api.post<Staff>('/api/business/invitations', invitation)

/** Yeni kod gönderir; eski kod geçersiz olur. */
export const resendCode = (recipientId: number) =>
  api.post<Staff>(`/api/business/invitation-recipients/${recipientId}/resend`)

export const cancelInvitation = (recipientId: number) =>
  api.post<Staff>(`/api/business/invitation-recipients/${recipientId}/cancel`)

/** Çalışanı işletmeden çıkarır; erişimi hemen kesilir. */
export const removeEmployee = (employeeId: number) => api.post<Staff>(`/api/business/employees/${employeeId}/remove`)
