import type { BusinessStatus } from './businesses'
import { api } from './client'

/** Sahibin kendi işletmesi veya başvurusu. */
export interface MyBusiness {
  status: BusinessStatus
  name: string
  /** "+90" ile başlar. */
  phone: string
  provinceId: number
  provinceName: string
  districtId: number
  districtName: string
  address: string
  taxNumber: string
  /** Yalnız reddedilen başvuruda dolu. */
  rejectionReason: string | null
}

export interface BusinessInfo {
  name: string
  phone: string
  districtId: number
  address: string
}

/** Başvuru hiç gönderilmediyse `null`. */
export const loadMyBusiness = () => api.get<MyBusiness | null>('/api/business')

/** İlk başvuru ve reddedilen başvurunun yeniden gönderilmesi (FR-11, FR-12). */
export const sendApplication = (application: BusinessInfo & { taxNumber: string }) =>
  api.put<MyBusiness>('/api/business/application', application)

/** Onaylı işletmenin bilgileri; yeniden onay gerekmez (FR-68). */
export const updateMyBusiness = (info: BusinessInfo) => api.put<MyBusiness>('/api/business', info)
