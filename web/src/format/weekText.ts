import type { DayHours, WeekDay, WorkingHours } from '../api/myPitches'
import { hourAt, hourText } from './formats'

/** Çalışma saatlerinin yazılışı (docs/05, Ekran 19). Pazartesi 1, pazar 7'dir. */

const DAYS = ['Pazartesi', 'Salı', 'Çarşamba', 'Perşembe', 'Cuma', 'Cumartesi', 'Pazar']

export function dayName(dayOfWeek: number): string {
  return DAYS[dayOfWeek - 1]!
}

/** "10:00–02:00", "Kapalı" */
export function hoursText({ openHour, closeHour }: DayHours): string {
  return openHour === null || closeHour === null ? 'Kapalı' : `${hourText(openHour)}–${hourText(closeHour)}`
}

export function isSameHours(first: DayHours | undefined, second: DayHours | undefined): boolean {
  return first?.openHour === second?.openHour && first?.closeHour === second?.closeHour
}

/** "Kapanış ertesi gün, cumartesi 02:00.", "24 saat açık."; aynı gün kapanıyorsa `undefined` */
export function closingText(dayOfWeek: number, openHour: number, closeHour: number): string | undefined {
  if (openHour === closeHour) return '24 saat açık.'
  if (closeHour > openHour) return undefined
  return `Kapanış ertesi gün, ${inSentence(nextDay(dayOfWeek))} ${hourText(closeHour)}.`
}

/** Bir önceki saatlerden farkı olan ileri tarihli değişiklikler: "pazartesi–perşembe 16:00–00:00, pazar kapalı" */
export function upcomingChanges({ current, upcoming }: WorkingHours): { validFrom: string; text: string }[] {
  return upcoming
    .map(({ validFrom, days }, index) => ({
      validFrom,
      text: differenceText(index === 0 ? current : upcoming[index - 1]!.days, days),
    }))
    .filter(({ text }) => text !== '')
}

/** Art arda gelen ve yeni saati aynı olan günler birleşir. */
function differenceText(old: WeekDay[] | null, week: WeekDay[]): string {
  const parts: { first: number; last: number; hours: DayHours }[] = []
  week.forEach((hours, index) => {
    if (isSameHours(old?.[index], hours)) return
    const part = parts.at(-1)
    if (part && part.last === hours.dayOfWeek - 1 && isSameHours(part.hours, hours)) part.last = hours.dayOfWeek
    else parts.push({ first: hours.dayOfWeek, last: hours.dayOfWeek, hours })
  })
  return parts
    .map(({ first, last, hours }) => {
      const days = first === last ? inSentence(first) : `${inSentence(first)}–${inSentence(last)}`
      return `${days} ${hours.openHour === null ? 'kapalı' : hoursText(hours)}`
    })
    .join(', ')
}

/** "Cuma, cumartesi 11:00'de kapanıyor ama cumartesi 10:00'da açılıyor." */
export function overlapText(dayOfWeek: number, week: WeekDay[]): string {
  const next = nextDay(dayOfWeek)
  const closeHour = week[dayOfWeek - 1]!.closeHour ?? 0
  const openHour = week[next - 1]!.openHour ?? 0
  const name = inSentence(next)
  return `${dayName(dayOfWeek)}, ${name} ${hourAt(closeHour)} kapanıyor ama ${name} ${hourAt(openHour)} açılıyor.`
}

function nextDay(dayOfWeek: number): number {
  return (dayOfWeek % 7) + 1
}

function inSentence(dayOfWeek: number): string {
  return dayName(dayOfWeek).toLocaleLowerCase('tr')
}
