import { api } from './client'

export type PlayerPosition = 'GOALKEEPER' | 'DEFENDER' | 'MIDFIELDER' | 'FORWARD' | 'ANY'
export type PlayerLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED'
export type AdStatus = 'OPEN' | 'FULL' | 'CLOSED'
export type JoinRequestStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN' | 'LEFT' | 'REMOVED' | 'DROPPED'

/** İlanda aranan oyuncu satırı (FR-48). */
export interface AdRow {
  id: number
  position: PlayerPosition
  level: PlayerLevel
  neededCount: number
  /** Kalan yer. */
  openCount: number
  /** 0 ise ücretsiz. */
  feePerPerson: number
}

/** Tüm ilanlar ve İlanlarım listelerindeki kayıt. */
export interface AdCardData {
  id: number
  status: AdStatus
  businessName: string
  pitchName: string
  districtName: string
  startsAt: string
  /** Cevap bekleyen istek sayısı; yalnız İlanlarım'da dolu. */
  pendingRequestCount: number | null
  positions: AdRow[]
}

/** İsteklerim listesindeki kayıt. */
export interface JoinRequestCardData {
  id: number
  adId: number
  status: JoinRequestStatus
  /** Rezervasyon iptal edildi; istek `ACCEPTED` kalır. */
  matchCancelled: boolean
  businessName: string
  pitchName: string
  districtName: string
  startsAt: string
  position: PlayerPosition
  level: PlayerLevel
}

export interface MyJoinRequest {
  id: number
  positionId: number
  status: JoinRequestStatus
  createdAt: string
  matchCancelled: boolean
  /** Yalnız istek kabul edilmişken dolu (FR-53). */
  ownerPhone: string | null
}

export interface IncomingRequest {
  id: number
  positionId: number
  playerName: string
}

export interface AdParticipant extends IncomingRequest {
  phone: string
}

/** İlanın ayrıntısı. Maça kalan süreye bilgisayarın saatiyle değil, buradaki alanlarla bakılır. */
export interface AdDetail {
  id: number
  /** Soran kişi ilanın sahibi. */
  own: boolean
  ownerName: string
  status: AdStatus
  /** Yalnız ilan sahibine gelir. Kapanmış ilanda `null` ise maça 30 dakikadan az kalmıştır. */
  closeReason: 'OWNER' | 'BOOKING_CANCELLED' | 'SUSPENDED' | 'REMOVED' | null
  businessName: string
  pitchName: string
  districtName: string
  provinceName: string
  startsAt: string
  note: string | null
  positions: AdRow[]
  /** Maça 1 saatten az kaldı veya maç başladı. */
  lastHour: boolean
  started: boolean
  ended: boolean
  /** Soran kişi ilanı şu an şikâyet edebilir. */
  complainable: boolean
  /** Soran kişi ilanı şikâyet etti. */
  complained: boolean
  /** Soran kişinin isteği; göndermediyse veya ilan kendisininse `null`. */
  myRequest: MyJoinRequest | null
  /** Bundan sonrası yalnız ilan sahibine gelir. Cevap bekleyenler, geliş sırasıyla. */
  requests: IncomingRequest[] | null
  participants: AdParticipant[] | null
  /** Gelmiş bütün istekler. */
  totalRequestCount: number | null
}

export interface NewAd {
  bookingId: number
  note: string | null
  positions: Omit<AdRow, 'id' | 'openCount'>[]
}

export const loadAd = (id: number) => api.get<AdDetail>(`/api/ads/${id}`)

export const openAd = (ad: NewAd) => api.post<AdDetail>('/api/ads', ad)

export const closeAd = (id: number) => api.post<AdDetail>(`/api/ads/${id}/close`)

/** İlanın bir satırına katılma isteği gönderir (FR-51). */
export const sendJoinRequest = (adId: number, positionId: number) =>
  api.post<AdDetail>(`/api/ads/${adId}/requests`, { positionId })

/** `withdraw` ve `leave` isteği gönderenin, diğerleri ilan sahibinindir. */
export type JoinRequestAction = 'withdraw' | 'leave' | 'accept' | 'reject' | 'remove'

/** İsteğin durumunu değiştirir; cevap, ilanın son hâlidir. Zaten o durumdaysa bir şey değişmez. */
export const changeJoinRequest = (requestId: number, action: JoinRequestAction) =>
  api.post<AdDetail>(`/api/join-requests/${requestId}/${action}`)
