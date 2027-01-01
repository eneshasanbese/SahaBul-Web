import { fieldRules } from './fieldRules'

export type PhoneType = 'mobile' | 'landline'

/** İşletme alanlarının kontrolü (FR-11); yazıları docs/05, Ekran 16'dadır. Hata yoksa `null` döndürür. */
export const businessRules = {
  name(name: string) {
    const length = name.trim().length
    if (length === 0) return 'İşletme adını yaz.'
    return length > 150 ? 'İşletme adı en çok 150 karakter olabilir.' : null
  },

  /** Numara "+90" ile başlar; `type` formda seçili türdür. */
  phone(phone: string, type: PhoneType) {
    if (type === 'mobile') return fieldRules.phone(phone)
    return /^\+90([234]\d{9}|850\d{7})$/.test(phone)
      ? null
      : 'Sabit hat 2, 3 veya 4 ile, 0850 numarası 850 ile başlar.'
  },

  place(provinceId: string, districtId: string) {
    if (provinceId === '') return 'İl ve ilçe seç.'
    return districtId === '' ? 'İlçe seç.' : null
  },

  address(address: string) {
    return address.trim() === '' ? 'Açık adresi yaz.' : null
  },

  taxNumber(taxNumber: string) {
    const trimmed = taxNumber.trim()
    if (trimmed === '') return 'Vergi numarasını yaz.'
    if (!/^[0-9]+$/.test(trimmed)) return 'Yalnız rakam yaz.'
    return trimmed.length > 30 ? 'Vergi numarası en çok 30 hane olabilir.' : null
  },
}
