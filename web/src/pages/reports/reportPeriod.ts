import type { DayRange } from '../../api/reports'
import { dayRange } from '../../format/formats'
import { addDays, addMonths, daysOfMonth, monthOf, weekdayNumber } from '../../format/months'

/** Hazır tarih seçenekleri, listedeki sırasıyla. */
export const periods = [
  { value: 'this-week', label: 'Bu hafta' },
  { value: 'this-month', label: 'Bu ay' },
  { value: 'last-month', label: 'Geçen ay' },
  { value: 'last-30-days', label: 'Son 30 gün' },
] as const

type Period = (typeof periods)[number]['value']

/** Raporun tarihi: hazır seçenek veya kişinin seçtiği aralık. */
export type ReportDates = { period: Period } | { period: 'range'; range: DayRange }

/** Adresteki tarih; yoksa veya geçersizse bu ay. */
export function readDates(params: URLSearchParams, today: string): ReportDates {
  const from = params.get('from')
  const to = params.get('to')
  if (from !== null && to !== null && isDay(from) && isDay(to) && from <= to && to <= today) {
    return { period: 'range', range: { from, to } }
  }
  const period = periods.find(({ value }) => value === params.get('period'))
  return { period: period?.value ?? 'this-month' }
}

/** Hazır seçeneğin günleri her seferinde bugünden bulunur. */
export function daysOf(dates: ReportDates, today: string): DayRange {
  switch (dates.period) {
    case 'this-week':
      return { from: addDays(today, 1 - weekdayNumber(today)), to: today }
    case 'this-month':
      return { from: `${monthOf(today)}-01`, to: today }
    case 'last-month': {
      const days = daysOfMonth(addMonths(monthOf(today), -1))
      return { from: days[0]!, to: days.at(-1)! }
    }
    case 'last-30-days':
      return { from: addDays(today, -29), to: today }
    case 'range':
      return dates.range
  }
}

/** Tarih alanının seçenekleri; seçilmiş aralık da kendi günleriyle listededir. */
export function periodOptions(dates: ReportDates, today: string): { value: string; label: string }[] {
  const selected =
    dates.period === 'range'
      ? [{ value: 'range', label: dayRange(dates.range.from, dates.range.to, today) }]
      : []
  return [...periods, ...selected, { value: 'choose', label: 'Aralık seç' }]
}

function isDay(text: string): boolean {
  return /^\d{4}-\d{2}-\d{2}$/.test(text) && daysOfMonth(monthOf(text)).includes(text)
}
