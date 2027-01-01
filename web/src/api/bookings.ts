import { api } from './client'
import type { PitchReview } from './pitches'
import type { UserRole } from '../session/user'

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

/** Rezervasyonlarım listesindeki bir kayıt (FR-31). */
export interface BookingCardData {
  id: number
  businessName: string
  pitchName: string
  districtName: string
  startsAt: string
  price: number
  /** Yalnız iptal edilmişse dolu. */
  cancelledByRole: UserRole | null
  /** Oyuncunun verdiği puan; yoksa veya yorumu kaldırıldıysa `null`. */
  rating: number | null
  /** Oyuncu maçı şu an değerlendirebilir. */
  reviewable: boolean
  /** Gelecek maçın açık veya dolmuş ilanı; yoksa `null`. */
  adStatus: 'OPEN' | 'FULL' | null
}

/**
 * Rezervasyonun, soran kişinin rolüne göre doldurulan ayrıntısı. Maçın hâline bilgisayarın saatiyle değil, buradaki
 * alanlarla bakılır.
 */
export interface BookingDetail {
  id: number
  status: 'CONFIRMED' | 'CANCELLED'
  source: 'APP' | 'PHONE'
  startsAt: string
  price: number
  pitchId: number
  businessName: string
  pitchName: string
  districtName: string
  provinceName: string
  address: string
  started: boolean
  ended: boolean
  /** Soran kişi şu an iptal edebilir mi? */
  cancellable: boolean
  /** Oyuncuya gelmez. `enteredByName`: telefon rezervasyonunu giren kişi. */
  customer: { fullName: string; phone: string; enteredByName: string | null } | null
  /** `name` oyuncuya gelmez. `reason`, oyuncu kendisi iptal ettiyse `null`. */
  cancellation: { cancelledAt: string; role: UserRole; name: string | null; reason: string | null } | null
  /** Bundan sonrası yalnız oyuncuya gelir. */
  refund: { amount: number; refundedAt: string } | null
  /** Yazmadıysa veya kaldırıldıysa `null`. */
  review: PitchReview | null
  /** Oyuncu maçı şu an değerlendirebilir. */
  reviewable: boolean
  /** Açık veya dolmuş ilanı; yoksa `null`. */
  ad: { id: number; status: 'OPEN' | 'FULL'; openCount: number } | null
  /** Oyuncu şu an ilan açabilir. */
  adAllowed: boolean
}

export const loadBooking = (id: number) => api.get<BookingDetail>(`/api/bookings/${id}`)

/** Oyuncunun kendi rezervasyonunu iptal eder; cevap, iptal edilmiş hâlidir. */
export const cancelBooking = (id: number) => api.post<BookingDetail>(`/api/bookings/${id}/cancel`)

/** Oynanan maçı değerlendirir; cevap, rezervasyonun yorumlu hâlidir. */
export const reviewBooking = (id: number, rating: number, comment: string) =>
  api.post<BookingDetail>(`/api/bookings/${id}/review`, { rating, comment })

/** İşletmenin veya yöneticinin gerekçeyle iptali; cevap, iptal edilmiş hâlidir. */
export const cancelBookingAsStaff = (id: number, reason: string) =>
  api.post<BookingDetail>(`/api/bookings/${id}/staff-cancel`, { reason })
