import type { PitchStatus } from './businesses'
import type { BookingConflict } from './calendar'
import { api } from './client'
import type { PitchPageData } from './pitches'

/** İşletmenin kendi saha listesindeki kart. */
export interface MyPitchCard {
  id: number
  name: string
  covered: boolean
  playersPerSide: number
  status: PitchStatus
  coverPhotoId: number | null
  averageRating: number | null
  reviewCount: number
}

/** Formda değiştirilen bilgiler (FR-15). */
export interface PitchInfo {
  name: string
  description: string | null
  covered: boolean
  playersPerSide: number
  hasShower: boolean
  hasParking: boolean
}

export type PitchPrices = PitchPageData['prices']

/** İşletmenin düzenlediği saha. */
export interface MyPitch extends PitchInfo {
  id: number
  status: PitchStatus
  hoursMissing: boolean
  pricesMissing: boolean
  /** Biri bile eksikse `null`. */
  prices: PitchPrices | null
  /** İlki kapaktır. */
  photoIds: number[]
  averageRating: number | null
  reviewCount: number
}

/** Bir günün saatleri; saha o gün kapalıysa ikisi de `null`. Kapanış açılıştan büyük değilse ertesi günün saatidir. */
export interface DayHours {
  openHour: number | null
  closeHour: number | null
}

/** Haftanın bir günü; pazartesi 1, pazar 7. */
export type WeekDay = DayHours & { dayOfWeek: number }

export interface WorkingHours {
  /** Bugün geçerli saatler, pazartesiden pazara; hiç girilmediyse `null`. */
  current: WeekDay[] | null
  /** İleri tarihli değişiklikler, tarih sırasıyla. */
  upcoming: { validFrom: string; days: WeekDay[] }[]
}

const base = '/api/business/pitches'

export const loadMyPitches = () => api.get<MyPitchCard[]>(base)

export const loadMyPitch = (id: number) => api.get<MyPitch>(`${base}/${id}`)

/** Yeni saha yayında başlamaz (FR-15). */
export const addPitch = (info: PitchInfo) => api.post<MyPitch>(base, info)

export const updatePitch = (id: number, info: PitchInfo) => api.put<MyPitch>(`${base}/${id}`, info)

export const updatePrices = (id: number, prices: PitchPrices) => api.put<MyPitch>(`${base}/${id}/prices`, prices)

export const publishPitch = (id: number) => api.post<MyPitch>(`${base}/${id}/publish`)

export const unpublishPitch = (id: number) => api.post<MyPitch>(`${base}/${id}/unpublish`)

/** Fotoğraf işlemlerinin cevabı, yeni sırayla bütün fotoğraflardır. */
export const addPhoto = (id: number, jpeg: Blob) => {
  const form = new FormData()
  form.append('file', jpeg, 'photo.jpg')
  return api.post<number[]>(`${base}/${id}/photos`, form)
}

export const deletePhoto = (id: number, photoId: number) => api.delete<number[]>(`${base}/${id}/photos/${photoId}`)

export const makeCover = (id: number, photoId: number) => api.post<number[]>(`${base}/${id}/photos/${photoId}/cover`)

export const loadWorkingHours = (id: number) => api.get<WorkingHours>(`${base}/${id}/working-hours`)

/** `validFrom` `null` ise değişiklik bugün başlar. */
export const updateWorkingHours = (id: number, validFrom: string | null, days: WeekDay[]) =>
  api.put<WorkingHours>(`${base}/${id}/working-hours`, { validFrom, days })

/** İşlem gelecekteki rezervasyonlarla çakışırsa çakışanları, çakışmazsa işlemin sonucunu verir (FR-21). */
export type ChangeResult<T> = { saved: T } | { conflicts: BookingConflict[] }
