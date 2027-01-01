import type { PlayerLevel, PlayerPosition } from '../../api/ads'
import type { Province } from '../../api/provinces'
import { placeText, type FilterChip } from '../../components/filters'
import { shortDate } from '../../format/formats'
import { isDay } from '../../format/hourOptions'
import { levels, levelTexts, positions, positionTexts } from './adTexts'

/** İlan listesinde seçilen filtreler; seçilmeyen `null`'dır (FR-50). */
export interface AdFilter {
  provinceId: number | null
  districtId: number | null
  /** Maçın günü, "2026-12-26". */
  date: string | null
  position: PlayerPosition | null
  level: PlayerLevel | null
}

/** "Fark etmez" satırı her mevkiye uyduğu için ayrıca seçilmez. */
export const filterPositions = positions.filter((position) => position !== 'ANY')

/** Filtreyi sayfanın adresinden okur; elle bozulmuş değer yok sayılır. */
export function readFilter(params: URLSearchParams): AdFilter {
  const provinceId = idOf(params.get('provinceId'))
  const date = params.get('date')
  return {
    provinceId,
    districtId: provinceId === null ? null : idOf(params.get('districtId')),
    date: date !== null && isDay(date) ? date : null,
    position: filterPositions.find((position) => position === params.get('position')) ?? null,
    level: levels.find((level) => level === params.get('level')) ?? null,
  }
}

export function toParams(filter: AdFilter): URLSearchParams {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(filter)) {
    if (value !== null) params.set(name, String(value))
  }
  return params
}

/** Seçili filtrelerin etiketleri. */
export function chipsOf(filter: AdFilter, provinces: Province[]): FilterChip<AdFilter>[] {
  const { provinceId, districtId, date, position, level } = filter
  const chips: FilterChip<AdFilter>[] = []
  if (provinceId !== null) {
    chips.push({
      name: 'place',
      text: placeText(provinces, provinceId, districtId),
      rest: { ...filter, provinceId: null, districtId: null },
    })
  }
  if (date !== null) chips.push({ name: 'date', text: shortDate(date), rest: { ...filter, date: null } })
  if (position !== null) {
    chips.push({ name: 'position', text: positionTexts[position], rest: { ...filter, position: null } })
  }
  if (level !== null) chips.push({ name: 'level', text: levelTexts[level], rest: { ...filter, level: null } })
  return chips
}

const idOf = (text: string | null) => (text !== null && /^[1-9]\d{0,9}$/.test(text) ? Number(text) : null)
