import { parsePrice } from '../format/price'

const MAX_NAME = 100

export const pitchRules = {
  name(text: string): string | null {
    const { length } = text.trim()
    if (length === 0) return 'Saha adını yaz.'
    return length > MAX_NAME ? `Saha adı en çok ${MAX_NAME} karakter olabilir.` : null
  },
  playersPerSide: (value: string) => (value === '' ? 'Kaça kaç oynandığını seç.' : null),
  dayPrice: (text: string) => priceError(text, DAY_MISSING),
  eveningPrice: (text: string) => priceError(text, EVENING_MISSING),
  eveningStartHour: (value: string) => (value === '' ? 'Bir saat seç.' : null),
}

const DAY_MISSING = 'Gündüz fiyatını yaz.'
const EVENING_MISSING = 'Akşam fiyatını yaz.'
const ZERO = "Fiyat 0'dan büyük olmalı."

function priceError(text: string, missing: string): string | null {
  if (text.trim() === '') return missing
  const price = parsePrice(text)
  if (price === 'invalid') return 'Geçerli bir fiyat yaz.'
  return price === null ? ZERO : null
}

/** Gündüz ve akşam alanlarının ortak yazısı. Hataları farklıysa önce boş, sonra 0 yazılan alanınki görünür. */
export function pricePairError(day?: string, evening?: string): string | undefined {
  if (day === DAY_MISSING && evening === EVENING_MISSING) return 'Gündüz ve akşam fiyatını yaz.'
  return [DAY_MISSING, EVENING_MISSING, ZERO].find((text) => text === day || text === evening) ?? day ?? evening
}
