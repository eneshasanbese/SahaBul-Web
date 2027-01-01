import { parsePrice } from '../format/price'

/** Bir ilandaki en çok satır (FR-48). */
export const MAX_AD_ROWS = 5

const MAX_COUNT = 10
const NO_POSITION = 'Mevki seç.'
const NO_COUNT = 'Kaç kişi aradığını yaz.'

export const adRules = {
  position: (value: string) => (value === '' ? NO_POSITION : null),
  count(text: string): string | null {
    if (text === '') return NO_COUNT
    const count = Number(text)
    return count < 1 || count > MAX_COUNT ? `Kişi sayısı 1 ile ${MAX_COUNT} arasında olmalı.` : null
  },
  /** Ücret 0 olabilir (FR-49). */
  fee(text: string): string | null {
    if (text.trim() === '') return 'Ücreti yaz. Ücretsizse 0 yaz.'
    return parsePrice(text) === 'invalid' ? 'Geçerli bir ücret yaz.' : null
  },
}

/** Mevki ve kişi sayısının, alanların altındaki ortak yazısı. */
export function playerPairError(position?: string, count?: string): string | undefined {
  if (position === NO_POSITION && count === NO_COUNT) return 'Mevki seç ve kaç kişi aradığını yaz.'
  return position && count ? `${position} ${count}` : position || count
}
