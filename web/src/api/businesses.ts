import { api } from './client'

export type BusinessStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

/** Yöneticinin işletme listesindeki kart. */
export interface BusinessCardData {
  id: number
  name: string
  districtName: string
  provinceName: string
  ownerName: string
  ownerSuspended: boolean
  pitchCount: number
  submittedAt: string
  /** Karar verilmediyse `null`. */
  decidedAt: string | null
}

export type PitchStatus = 'UNPUBLISHED' | 'HOURS_MISSING' | 'PRICES_MISSING' | 'PUBLISHED'

/** İşletmenin yöneticiye görünen bütün bilgileri. */
export interface BusinessDetail {
  id: number
  name: string
  status: BusinessStatus
  ownerName: string
  ownerEmail: string
  phone: string
  districtName: string
  provinceName: string
  address: string
  taxNumber: string
  /** Yalnız reddedilen başvuruda dolu. */
  rejectionReason: string | null
  submittedAt: string
  decidedAt: string | null
  /** Ekleniş sırasıyla. */
  pitches: { id: number; name: string; status: PitchStatus }[]
}

export const loadBusiness = (id: number) => api.get<BusinessDetail>(`/api/admin/businesses/${id}`)

/** Onay geri alınamaz (FR-12). */
export const approveBusiness = (id: number) => api.post(`/api/admin/businesses/${id}/approve`)

export const rejectBusiness = (id: number, reason: string) =>
  api.post(`/api/admin/businesses/${id}/reject`, { reason })

export const countPendingBusinesses = async () =>
  (await api.get<{ count: number }>('/api/admin/businesses/pending-count')).count
