import { api } from './client'

/** İşletmenin takvimdeki sahaları, ekleniş sırasıyla. */
export interface CalendarData {
  businessName: string
  /** Sahip askıdaysa çalışan takvimi yalnız görür (FR-70). */
  ownerSuspended: boolean
  pitches: { id: number; name: string }[]
}

/** Takvimin bir saati. `started`, backend'in saatine göredir; bilgisayarın saatine bakılmaz. */
export type CalendarSlot = { startsAt: string; started: boolean } & (
  | { type: 'APP' | 'PHONE'; bookingId: number; customerName: string; price: number }
  /** Bir oyuncunun ödemesi bekleniyor. */
  | { type: 'HELD'; holdExpiresAt: string }
  | { type: 'CLOSED'; closureId: number; closedByName: string }
  /** `price`, sahanın fiyatı eksikse `null`. */
  | { type: 'FREE'; price: number | null }
)

export type FreeSlot = Extract<CalendarSlot, { type: 'FREE' }>
export type ClosedSlot = Extract<CalendarSlot, { type: 'CLOSED' }>

/** Bir sahanın bir günü. */
export interface CalendarDay {
  date: string
  today: string
  /** Saha yayında değilse telefon rezervasyonu girilemez (FR-30). */
  published: boolean
  /** `false` ise sahanın çalışma saatleri hiç girilmemiştir. */
  hoursEntered: boolean
  /** Saat sırasıyla; saha o gün kapalıysa boştur. */
  slots: CalendarSlot[]
}

/** Sahadaki bir işlemi engelleyen rezervasyon veya ödemesi beklenen saat (FR-21). */
export interface BookingConflict {
  bookingId: number
  status: 'CONFIRMED' | 'HELD'
  source: 'APP' | 'PHONE'
  startsAt: string
  /** Ödeme beklenirken `null`. */
  customerName: string | null
  price: number
  /** Yalnız ödeme beklenirken dolu. */
  holdExpiresAt: string | null
}

/** `businessId` yalnız yöneticide verilir; sahip ve çalışan kendi işletmesini görür. */
export const loadCalendar = (businessId: number | null) =>
  api.get<CalendarData>(
    businessId === null ? '/api/business/calendar' : `/api/admin/businesses/${businessId}/calendar`,
  )

/** `date` verilmezse bugün; hangi gün olduğunu backend belirler. */
export const loadCalendarDay = (pitchId: number, date: string | null) =>
  api.get<CalendarDay>(`/api/pitches/${pitchId}/calendar`, { date })

/** Başlangıçtan sonraki `hourCount` saati kapatır; zaten kapalı olanlar kapalı kalır (FR-20). */
export const closeSlots = (pitchId: number, startsAt: string, hourCount: number) =>
  api.post(`/api/business/pitches/${pitchId}/closures`, { startsAt, hourCount })

export const reopenSlot = (pitchId: number, closureId: number) =>
  api.delete(`/api/business/pitches/${pitchId}/closures/${closureId}`)

export interface PhoneBooking {
  startsAt: string
  customerName: string
  customerPhone: string
}

export const addPhoneBooking = (pitchId: number, booking: PhoneBooking) =>
  api.post<{ id: number }>(`/api/business/pitches/${pitchId}/phone-bookings`, booking)
