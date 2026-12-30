import { api } from './client'

/** Ödeme için 5 dakika ayrılan saat (FR-28). Sonradan okunamaz; Ödeme sayfasına bu bilgiyle gidilir. */
export interface SlotHold {
  id: number
  businessName: string
  pitchName: string
  districtName: string
  startsAt: string
  price: number
  /** Maça 3 saatten az var; ödemek için onay gerekir. */
  nonRefundable: boolean
  /** Sürenin biteceği an, bu bilgisayarın saatiyle. */
  expiresAt: number
}

export async function holdSlot(pitchId: number, startsAt: string): Promise<SlotHold> {
  const { remainingSeconds, ...hold } = await api.post<Omit<SlotHold, 'expiresAt'> & { remainingSeconds: number }>(
    '/api/bookings',
    { pitchId, startsAt },
  )
  return { ...hold, expiresAt: Date.now() + remainingSeconds * 1000 }
}

export const releaseHold = (bookingId: number) => api.delete(`/api/bookings/${bookingId}/hold`)
