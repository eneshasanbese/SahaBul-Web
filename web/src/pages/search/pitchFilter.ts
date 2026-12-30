import type { Province } from '../../api/provinces'
import { hourText, money, moneyRange, shortDate } from '../../format/formats'

/** Aramada seçilen filtreler; seçilmeyen `null`'dır (FR-22). */
export interface PitchFilter {
  provinceId: number | null
  districtId: number | null
  /** "2026-12-26" */
  date: string | null
  hour: number | null
  minPrice: number | null
  maxPrice: number | null
  minRating: number | null
}

const ID = /^[1-9]\d{0,9}$/
const PRICE = /^\d{1,8}(\.\d{1,2})?$/

/** Filtreyi sayfanın adresinden okur. Elle bozulmuş değer yok sayılır; backend'in kabul etmeyeceği filtre oluşmaz. */
export function readFilter(params: URLSearchParams): PitchFilter {
  const provinceId = numberOf(params.get('provinceId'), ID)
  const hour = numberOf(params.get('hour'), /^(1?\d|2[0-3])$/)
  const date = params.get('date')
  const timed = provinceId !== null && hour !== null && date !== null && isDay(date)
  // 0 fiyat filtre sayılmaz
  const minPrice = numberOf(params.get('minPrice'), PRICE) || null
  const maxPrice = numberOf(params.get('maxPrice'), PRICE) || null
  const reversed = minPrice !== null && maxPrice !== null && maxPrice < minPrice
  return {
    provinceId,
    districtId: provinceId === null ? null : numberOf(params.get('districtId'), ID),
    date: timed ? date : null,
    hour: timed ? hour : null,
    minPrice,
    maxPrice: reversed ? null : maxPrice,
    minRating: numberOf(params.get('minRating'), /^[34]$/),
  }
}

/** Sayfanın adresi: filtre ve arama metni. */
export function toParams(filter: PitchFilter, search: string): URLSearchParams {
  const params = new URLSearchParams()
  if (search !== '') params.set('search', search)
  for (const [name, value] of Object.entries(filter)) {
    if (value !== null) params.set(name, String(value))
  }
  return params
}

export interface FilterChip {
  name: string
  text: string
  /** Etiket kalkınca kalan filtre. */
  rest: PitchFilter
}

/** Seçili filtrelerin etiketleri. İl adları gelmediyse veya il listede yoksa etikette "Seçilen il" yazar. */
export function chipsOf(filter: PitchFilter, provinces: Province[]): FilterChip[] {
  const { provinceId, districtId, date, hour, minPrice, maxPrice, minRating } = filter
  const chips: FilterChip[] = []
  if (provinceId !== null) {
    const province = provinces.find((row) => row.id === provinceId)
    const district = province?.districts.find((row) => row.id === districtId)
    const names = [province?.name ?? 'Seçilen il', district?.name]
    chips.push({
      name: 'place',
      text: names.filter((name) => name !== undefined).join(', '),
      // Tarih ve saat il olmadan aranamaz
      rest: { ...filter, provinceId: null, districtId: null, date: null, hour: null },
    })
  }
  if (date !== null && hour !== null) {
    chips.push({
      name: 'time',
      text: `${shortDate(date)}, ${hourText(hour)}`,
      rest: { ...filter, date: null, hour: null },
    })
  }
  if (minPrice !== null || maxPrice !== null) {
    chips.push({ name: 'price', text: priceText(minPrice, maxPrice), rest: { ...filter, minPrice: null, maxPrice: null } })
  }
  if (minRating !== null) {
    chips.push({ name: 'rating', text: `${minRating} ve üstü`, rest: { ...filter, minRating: null } })
  }
  return chips
}

function priceText(min: number | null, max: number | null): string {
  if (min !== null && max !== null) return moneyRange(min, max)
  return min !== null ? `En az ${money(min)}` : `En çok ${money(max!)}`
}

function numberOf(text: string | null, format: RegExp): number | null {
  return text !== null && format.test(text) ? Number(text) : null
}

function isDay(text: string): boolean {
  const time = /^\d{4}-\d{2}-\d{2}$/.test(text) ? Date.parse(`${text}T00:00:00Z`) : NaN
  return !Number.isNaN(time) && new Date(time).toISOString().startsWith(text)
}
