/** Seçilebilen günler ve saatler. Bilgisayarın saat dilimi ne olursa olsun Türkiye saatine (UTC+3) bakılır. */

const TURKEY_OFFSET_MS = 3 * 60 * 60 * 1000
const DAY_MS = 24 * 60 * 60 * 1000
const DAYS_AHEAD = 14
const HOURS = Array.from({ length: 24 }, (_, hour) => hour)

/** Saat, tam başladığı anda da başlamış sayılır. */
export function hasStarted(day: string, hour: number): boolean {
  return Date.parse(`${day}T00:00:00Z`) + hour * 60 * 60 * 1000 <= Date.now() + TURKEY_OFFSET_MS
}

/** Bugün ve sonraki 14 gün; hiç saati kalmayan bugün listede yoktur. */
export function selectableDays(): string[] {
  return daysFrom(turkeyToday()).filter((day) => !hasStarted(day, 23))
}

/** Verilen gün ve sonraki 14 gün; `daysBack` verilirse o kadar gün önceden başlar. */
export function daysFrom(today: string, daysBack = 0): string[] {
  const first = Date.parse(`${today}T00:00:00Z`) - daysBack * DAY_MS
  return Array.from({ length: daysBack + DAYS_AHEAD + 1 }, (_, index) => dayOf(first + index * DAY_MS))
}

/** Türkiye'de şu anki gün. */
export function turkeyToday(): string {
  return dayOf(Date.now() + TURKEY_OFFSET_MS)
}

/** Backend'den gelen anın Türkiye'deki günü. */
export function turkeyDay(instant: string): string {
  return dayOf(Date.parse(instant) + TURKEY_OFFSET_MS)
}

/** Backend'den gelen anın Türkiye'deki saati. */
export function turkeyHour(instant: string): number {
  return new Date(Date.parse(instant) + TURKEY_OFFSET_MS).getUTCHours()
}

/** Backend'den gelen anın Türkiye'deki dakikası. */
export function turkeyMinute(instant: string): number {
  return new Date(Date.parse(instant) + TURKEY_OFFSET_MS).getUTCMinutes()
}

/** Metin "2026-12-26" biçiminde, takvimde olan bir gün mü? */
export function isDay(text: string): boolean {
  const time = /^\d{4}-\d{2}-\d{2}$/.test(text) ? Date.parse(`${text}T00:00:00Z`) : NaN
  return !Number.isNaN(time) && dayOf(time) === text
}

function dayOf(time: number): string {
  return new Date(time).toISOString().slice(0, 10)
}

/** Günün başlamamış saatleri; gün seçilmediyse bütün saatler. */
export function selectableHours(day: string | null): number[] {
  return day === null ? HOURS : HOURS.filter((hour) => !hasStarted(day, hour))
}

/** Form açıkken listeden düşen seçili değer, filtre uygulanana kadar alanda görünmeye devam eder. */
export function withSelected<T extends string | number>(options: T[], selected: T | null): T[] {
  return selected === null || options.includes(selected) ? options : [...options, selected].sort((a, b) => (a < b ? -1 : 1))
}
