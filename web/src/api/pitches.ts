import { api } from './client'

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

export const thumbnailUrl = (photoId: number) => `/api/photos/${photoId}/thumbnail`

export const removeFavorite = (pitchId: number) => api.delete(`/api/favorites/${pitchId}`)
