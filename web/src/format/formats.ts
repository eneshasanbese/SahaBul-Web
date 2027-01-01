import { daysFrom, turkeyDay, turkeyHour, turkeyMinute } from './hourOptions'

/**
 * Tarih, saat, para ve puanın sayfadaki yazılışı (docs/05, Yazım biçimleri). Gün "2026-12-26" biçimindedir;
 * `startsAt` gibi anlar backend'den geldiği hâliyle verilir ve Türkiye saatiyle yazılır.
 */

const WEEKDAYS = ['Paz', 'Pzt', 'Sal', 'Çar', 'Per', 'Cum', 'Cmt']

/** Haftalık tabloların sütunları. */
export const WEEKDAYS_FROM_MONDAY = [...WEEKDAYS.slice(1), WEEKDAYS[0]!]

const MONTHS = [
  'Ocak',
  'Şubat',
  'Mart',
  'Nisan',
  'Mayıs',
  'Haziran',
  'Temmuz',
  'Ağustos',
  'Eylül',
  'Ekim',
  'Kasım',
  'Aralık',
]

/** Sayının okunuşuna uyan "-da" eki: son hanesine, o 0 ise onlar basamağına göre. */
const AT_ONES = ['', 'de', 'de', 'te', 'te', 'te', 'da', 'de', 'de', 'da']
const AT_TENS = ['', 'da', 'de', 'da', 'ta', 'de']

/** Sayının okunuşuna uyan "-i" eki: "184'ü". */
const OF_ONES = ['', 'i', 'si', 'ü', 'ü', 'i', 'sı', 'si', 'i', 'u']
const OF_TENS = ['', 'u', 'si', 'u', 'ı', 'si', 'ı', 'i', 'i', 'ı']

const MONTHS_AT = ['ta', 'ta', 'ta', 'da', 'ta', 'da', 'da', 'ta', 'de', 'de', 'da', 'ta']

/** Yılın okunuşuna uyan "-a" eki: "2027'ye". */
const TO_ONES = ['', 'e', 'ye', 'e', 'e', 'e', 'ya', 'ye', 'e', 'a']
const TO_TENS = ['e', 'a', 'ye', 'a', 'a', 'ye', 'a', 'e', 'e', 'a']

const whole = new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 0 })
const withKurus = new Intl.NumberFormat('tr-TR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

/** "Cmt 26 Aralık" */
export function dayDate(day: string): string {
  const { weekday, date, month } = partsOf(day)
  return `${weekday} ${date} ${month}`
}

/** "Cmt 26 Ara" */
export function shortDate(day: string): string {
  const { weekday, date, month } = partsOf(day)
  return `${weekday} ${date} ${month.slice(0, 3)}`
}

/** "20 Aralık"; bu yıl değilse "20 Aralık 2025" */
export function dateText(day: string, today: string): string {
  const { date, month } = partsOf(day)
  const year = day.slice(0, 4)
  return year === today.slice(0, 4) ? `${date} ${month}` : `${date} ${month} ${year}`
}

/** "Bugün", "Dün", sonra tarih. */
export function dayName(day: string, today: string): string {
  if (day === today) return 'Bugün'
  return daysFrom(day)[1] === today ? 'Dün' : dateText(day, today)
}

/** "22 Aralık'ta"; bu yıl değilse "20 Aralık 2025'te" */
export function dateAt(day: string, today: string): string {
  const year = day.slice(0, 4)
  const suffix = year === today.slice(0, 4) ? MONTHS_AT[Number(day.slice(5, 7)) - 1] : atSuffix(Number(year) % 100)
  return `${dateText(day, today)}'${suffix}`
}

/** "10 Eylül'den beri"; bu yıl değilse "10 Eylül 2026'dan beri" */
export function dateSince(day: string, today: string): string {
  return `${dateAt(day, today)}n beri`
}

/** "29 Aralık'a kadar"; bu yıl değilse "3 Ocak 2027'ye kadar" */
export function dateUntil(day: string, today: string): string {
  const year = Number(day.slice(0, 4))
  if (day.slice(0, 4) !== today.slice(0, 4)) {
    const suffix = year % 10 === 0 ? TO_TENS[(year % 100) / 10] : TO_ONES[year % 10]
    return `${dateText(day, today)}'${suffix} kadar`
  }
  // Ayın "-da" ekindeki ünlü: Aralık'ta → Aralık'a, Eylül'de → Eylül'e
  return `${dateText(day, today)}'${MONTHS_AT[Number(day.slice(5, 7)) - 1]!.slice(1)} kadar`
}

/** "1–24 Aralık", "28 Kas – 24 Ara", "28 Ara 2025 – 5 Oca 2026"; tek günse yalnız tarih. */
export function dayRange(from: string, to: string, today: string): string {
  const shortDay = (day: string) => `${partsOf(day).date} ${monthText(day)}`
  const year = to.slice(0, 4)
  if (from === to) return dateText(to, today)
  if (from.slice(0, 4) !== year) return `${shortDay(from)} ${from.slice(0, 4)} – ${shortDay(to)} ${year}`
  if (from.slice(0, 7) === to.slice(0, 7)) return `${partsOf(from).date}–${dateText(to, today)}`
  return `${shortDay(from)} – ${shortDay(to)}${year === today.slice(0, 4) ? '' : ` ${year}`}`
}

/** "Cmt" */
export function weekdayText(day: string): string {
  return partsOf(day).weekday
}

/** "Ara" */
export function monthText(day: string): string {
  return partsOf(day).month.slice(0, 3)
}

/** "2027-01" → "Ocak 2027" */
export function monthTitle(month: string): string {
  return `${partsOf(`${month}-01`).month} ${month.slice(0, 4)}`
}

/** "09:00" */
export function hourText(hour: number): string {
  return `${twoDigits(hour)}:00`
}

/** `hour` ile başlayan bir saat: "21:00–22:00", "23:00–00:00" */
export function hourRange(hour: number): string {
  return `${hourText(hour)}–${hourText((hour + 1) % 24)}`
}

/** Bir saatlik rezervasyonun günü ve saati: "Cmt 26 Aralık, 20:00–21:00" */
export function slotTime(startsAt: string): string {
  return `${dayDate(turkeyDay(startsAt))}, ${hourRange(turkeyHour(startsAt))}`
}

/** "Cmt 26 Ara, 21:00" */
export function shortDateTime(startsAt: string): string {
  return `${shortDate(turkeyDay(startsAt))}, ${hourText(turkeyHour(startsAt))}`
}

/** "18:07" */
export function timeText(instant: string): string {
  return `${twoDigits(turkeyHour(instant))}:${twoDigits(turkeyMinute(instant))}`
}

/** "18:07'de", "10:00'da" */
export function timeAt(instant: string): string {
  const hour = turkeyHour(instant)
  const minute = turkeyMinute(instant)
  return `${timeText(instant)}'${atSuffix(minute === 0 ? hour : minute)}`
}

/** "11:00'de" */
export function hourAt(hour: number): string {
  return `${hourText(hour)}'${atSuffix(hour)}`
}

/** "+905001112233" → "+90 500 111 22 33" */
export function phoneText(phone: string): string {
  return phone.replace(/^\+90(\d{3})(\d{3})(\d{2})(\d{2})$/, '+90 $1 $2 $3 $4')
}

/** "1.500 TL", "1.250,50 TL" */
export function money(amount: number): string {
  return `${amountText(amount)} TL`
}

/** "1.000–1.500 TL"; ikisi aynıysa "1.000 TL" */
export function moneyRange(lowest: number, highest: number): string {
  return lowest === highest ? money(lowest) : `${amountText(lowest)}–${money(highest)}`
}

/** Takımdaki kişi sayısının eki. */
const PLAYERS_TO: Record<number, string> = { 5: 'e', 6: 'ya', 7: 'ye', 8: 'e', 9: 'a', 10: 'a', 11: 'e' }

/** "7'ye 7" */
export function playersText(playersPerSide: number): string {
  return `${playersPerSide}'${PLAYERS_TO[playersPerSide] ?? 'e'} ${playersPerSide}`
}

export function pitchTypeText(covered: boolean): string {
  return covered ? 'Kapalı saha' : 'Açık saha'
}

/** "4,6", "4,0" */
export function ratingText(average: number): string {
  return average.toFixed(1).replace('.', ',')
}

/** "1.204" */
export function countText(count: number): string {
  return whole.format(count)
}

/** "184'ü", "50'si", "1.000'i" */
export function countOf(count: number): string {
  return `${countText(count)}'${ofSuffix(count)}`
}

/** Son ünlüye uyan ekin ünlüsü. */
const POSSESSIVE_VOWELS: Record<string, string> = {
  a: 'ı',
  ı: 'ı',
  o: 'u',
  u: 'u',
  e: 'i',
  i: 'i',
  ö: 'ü',
  ü: 'ü',
}

/** "Selin Ak'ın", "Can Su'nun" */
export function possessive(name: string): string {
  const letters = name.toLocaleLowerCase('tr').replace(/â/g, 'a').replace(/î/g, 'i').replace(/û/g, 'u')
  const lastVowel = letters.match(/[aıoueiöü](?=[^aıoueiöü]*$)/)?.[0] ?? 'i'
  const vowel = POSSESSIVE_VOWELS[lastVowel]
  return `${name}'${letters.endsWith(lastVowel) ? 'n' : ''}${vowel}n`
}

/** Adresi Google Haritalar'da açan bağlantı. */
export function mapUrl(address: string, districtName: string, provinceName: string): string {
  const query = encodeURIComponent(`${address}, ${districtName}, ${provinceName}`)
  return `https://www.google.com/maps/search/?api=1&query=${query}`
}

function amountText(amount: number): string {
  return (Number.isInteger(amount) ? whole : withKurus).format(amount)
}

/** 0–59 arası sayının eki. */
function atSuffix(value: number): string | undefined {
  if (value === 0) return 'da'
  return value % 10 === 0 ? AT_TENS[value / 10] : AT_ONES[value % 10]
}

function ofSuffix(value: number): string | undefined {
  if (value === 0) return 'ı'
  if (value % 1000 === 0) return 'i'
  if (value % 100 === 0) return 'ü'
  return value % 10 === 0 ? OF_TENS[(value % 100) / 10] : OF_ONES[value % 10]
}

function twoDigits(value: number): string {
  return String(value).padStart(2, '0')
}

function partsOf(day: string) {
  const date = new Date(`${day}T00:00:00Z`)
  return { weekday: WEEKDAYS[date.getUTCDay()]!, date: date.getUTCDate(), month: MONTHS[date.getUTCMonth()]! }
}
