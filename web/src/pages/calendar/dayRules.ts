import type { CalendarDay, CalendarSlot } from '../../api/calendar'
import { hourText } from '../../format/formats'
import { turkeyHour } from '../../format/hourOptions'

const HOUR_MS = 60 * 60 * 1000

const endOf = (slot: CalendarSlot) => Date.parse(slot.startsAt) + HOUR_MS

/** Kapatmanın başlayabileceği saatler. Dolu ve kapalı olanlar da vardır; çakışmayı backend söyler. */
export function startOptions(day: CalendarDay): CalendarSlot[] {
  return day.slots.filter((slot) => !slot.started)
}

/** "8 rezervasyon · 2 boş saat"; başlamamış saat kalmadıysa "8 rezervasyon", saha kapalıysa `null`. */
export function countsText(day: CalendarDay): string | null {
  if (day.slots.length === 0) return null
  const bookings = `${day.slots.filter(({ type }) => type === 'APP' || type === 'PHONE').length} rezervasyon`
  const upcoming = startOptions(day)
  if (upcoming.length === 0) return bookings
  return `${bookings} · ${upcoming.filter(({ type }) => type === 'FREE').length} boş saat`
}

/** Verilen sıradaki saatten önce saha kapalıysa "02:00–10:00 arası kapalı". */
export function gapBefore(day: CalendarDay, index: number): string | null {
  const previous = day.slots[index - 1]
  const slot = day.slots[index]
  if (!previous || !slot || endOf(previous) >= Date.parse(slot.startsAt)) return null
  return `${hourText((turkeyHour(previous.startsAt) + 1) % 24)}–${hourText(turkeyHour(slot.startsAt))} arası kapalı`
}

/** Verilen saatten başlayarak saha art arda kaç saat açık? Gün bitince durur. */
export function openHours(day: CalendarDay, startsAt: string): number {
  const first = day.slots.findIndex((slot) => slot.startsAt === startsAt)
  let last = first
  while (day.slots[last + 1] && endOf(day.slots[last]!) === Date.parse(day.slots[last + 1]!.startsAt)) last++
  return last - first + 1
}
