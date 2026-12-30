/** Tarih, saat, para ve puanın sayfadaki yazılışı (docs/05, Yazım biçimleri). Gün "2026-12-26" biçimindedir. */

const WEEKDAYS = ['Paz', 'Pzt', 'Sal', 'Çar', 'Per', 'Cum', 'Cmt']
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

/** "09:00" */
export function hourText(hour: number): string {
  return `${String(hour).padStart(2, '0')}:00`
}

/** "1.500 TL", "1.250,50 TL" */
export function money(amount: number): string {
  return `${amountText(amount)} TL`
}

/** "1.000–1.500 TL"; ikisi aynıysa "1.000 TL" */
export function moneyRange(lowest: number, highest: number): string {
  return lowest === highest ? money(lowest) : `${amountText(lowest)}–${money(highest)}`
}

/** "4,6", "4,0" */
export function ratingText(average: number): string {
  return average.toFixed(1).replace('.', ',')
}

/** "1.204" */
export function countText(count: number): string {
  return whole.format(count)
}

function amountText(amount: number): string {
  return (Number.isInteger(amount) ? whole : withKurus).format(amount)
}

function partsOf(day: string) {
  const date = new Date(`${day}T00:00:00Z`)
  return { weekday: WEEKDAYS[date.getUTCDay()]!, date: date.getUTCDate(), month: MONTHS[date.getUTCMonth()]! }
}
