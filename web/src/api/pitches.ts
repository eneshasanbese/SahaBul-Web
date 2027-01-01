import { api } from './client'
import type { Page } from './usePagedList'

/** Arama ve favori listesindeki saha. */
export interface PitchCardData {
  id: number
  businessName: string
  name: string
  districtName: string
  coverPhotoId: number | null
  averageRating: number | null
  reviewCount: number
  lowestPrice: number | null
  highestPrice: number | null
  /** Yalnız tarih ve saatle aranınca doludur. */
  slotPrice: number | null
  /** Yayından kalkan saha favorilerde `false` ve fiyatsız kalır. */
  visible: boolean
}

export interface PitchReview {
  id: number
  authorName: string
  createdAt: string
  rating: number
  comment: string
  /** Soran kişi yorumu şu an şikâyet edebilir. */
  complainable: boolean
  /** Soran kişi yorumu şikâyet etti. */
  complained: boolean
  replies: ReviewReply[]
}

export interface ReviewReply {
  id: number
  /** İşletmenin cevabında işletmenin adıdır. */
  authorName: string
  businessReply: boolean
  createdAt: string
  text: string
  complainable: boolean
  complained: boolean
}

/** Saha yorumlarının bir sayfası ve sahanın puanı. */
export interface PitchReviews {
  businessName: string
  pitchName: string
  /** Yorum yoksa `null`. */
  averageRating: number | null
  reviewCount: number
  /** Yeniden eskiye. */
  reviews: Page<PitchReview>
}

/** Saha sayfasındaki bilgiler. */
export interface PitchPageData {
  id: number
  businessName: string
  name: string
  description: string | null
  covered: boolean
  playersPerSide: number
  hasShower: boolean
  hasParking: boolean
  address: string
  districtName: string
  provinceName: string
  prices: {
    weekdayDay: number
    weekdayEvening: number
    weekendDay: number
    weekendEvening: number
    eveningStartHour: number
  }
  photoIds: number[]
  averageRating: number | null
  reviewCount: number
  favorite: boolean
  latestReviews: PitchReview[]
}

/** Bir saat; dolu saatin nedeni bildirilmez. */
export interface Slot {
  startsAt: string
  price: number
  available: boolean
}

/** Bir günün başlamamış saatleri. `closed` değilken liste boşsa bugünün saatleri bitmiştir. */
export interface DaySlots {
  date: string
  today: string
  closed: boolean
  slots: Slot[]
}

export const loadPitch = (id: number) => api.get<PitchPageData>(`/api/pitches/${id}`)

/** Gün verilmezse bugünün saatleri gelir. */
export const loadSlots = (id: number, date: string | null) =>
  api.get<DaySlots>(`/api/pitches/${id}/slots`, { date })

/** Cevap, yorumun bütün cevaplarıyla son hâlidir. */
export const replyToReview = (reviewId: number, text: string) =>
  api.post<PitchReview>(`/api/reviews/${reviewId}/replies`, { text })

export const photoUrl = (photoId: number) => `/api/photos/${photoId}`

export const thumbnailUrl = (photoId: number) => `/api/photos/${photoId}/thumbnail`

export const addFavorite = (pitchId: number) => api.put(`/api/favorites/${pitchId}`)

export const removeFavorite = (pitchId: number) => api.delete(`/api/favorites/${pitchId}`)
