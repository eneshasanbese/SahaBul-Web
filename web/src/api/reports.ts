import { api } from './client'

/** Seçilen tarih ve sahanın doluluğu ve geliri (FR-59, FR-60). */
export interface Report {
  /** İşletmenin bütün sahaları, tek saha seçilse de. */
  pitches: { id: number; name: string }[]
  /** Kapatılmamış açık saatler. */
  openHours: number
  bookedHours: number
  closedHours: number
  /** Açık saat yoksa `null`. */
  occupancyPercent: number | null
  appBookings: number
  /** İadeler düşülmüştür. */
  appIncome: number
  phoneBookings: number
  phoneIncome: number
  totalIncome: number
  /** Aralıkta en az bir gün açık olan saatler, 00:00'dan başlayarak. */
  occupancy: OccupancyRow[]
}

export interface OccupancyRow {
  hour: number
  /** Pazartesiden pazara; o gün o saatte hiç açık olunmadıysa `null`. */
  percents: (number | null)[]
}

/** İki gün de dahildir. */
export interface DayRange {
  from: string
  to: string
}

/** `pitchId` `null` ise bütün sahaların raporudur. */
export function loadReport({ from, to }: DayRange, pitchId: number | null): Promise<Report> {
  const query = new URLSearchParams({ from, to })
  if (pitchId !== null) query.set('pitchId', String(pitchId))
  return api.get<Report>(`/api/business/report?${query}`)
}
