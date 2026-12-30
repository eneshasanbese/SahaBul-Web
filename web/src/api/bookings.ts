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

/** Bir ödeme denemesinin sonucu; `declineReason` yalnız kart reddedildiyse doludur. */
export interface PaymentResult {
  status: 'SUCCEEDED' | 'DECLINED'
  declineReason: string | null
}

export interface PaymentRequest {
  /** Her denemenin kendi kimliği; aynı kimlikle ikinci ödeme alınmaz (FR-35). */
  requestId: string
  cardHolder: string
  cardNumber: string
  expiry: string
  cvv: string
  nonRefundableAccepted: boolean
}

export const payBooking = (bookingId: number, payment: PaymentRequest) =>
  api.post<PaymentResult>(`/api/bookings/${bookingId}/payments`, payment)

/** Bağlantı koptuysa ödemenin sonucunu sorar (FR-38). İstek backend'e hiç ulaşmadıysa `NOT_FOUND` alır. */
export const loadPaymentResult = (bookingId: number, requestId: string) =>
  api.get<PaymentResult>(`/api/bookings/${bookingId}/payments/${requestId}`)

export const releaseHold = (bookingId: number) => api.delete(`/api/bookings/${bookingId}/hold`)
