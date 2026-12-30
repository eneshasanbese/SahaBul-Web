/** Kart alanlarının kontrolü (FR-32, FR-33); yazıları docs/05, Ekran 10'dadır. Hata yoksa `null` döndürür. */
export const cardRules = {
  holder(holder: string) {
    return holder.trim() === '' ? 'Kart üzerindeki ismi yaz.' : null
  },

  /** Boşluklu veya boşluksuz yazılmış 16 rakam. */
  number(number: string) {
    const digits = number.replaceAll(' ', '')
    return /^\d{16}$/.test(digits) && passesLuhn(digits) ? null : 'Kart numarası geçersiz.'
  },

  /** "AA/YY"; içinde bulunulan ay geçerlidir. `today` "2026-12-26" biçimindedir. */
  expiry(expiry: string, today: string) {
    if (!/^(0[1-9]|1[0-2])\/\d{2}$/.test(expiry)) return 'Son kullanma tarihini AA/YY olarak yaz.'
    const month = `20${expiry.slice(3)}-${expiry.slice(0, 2)}`
    return month < today.slice(0, 7) ? 'Son kullanma tarihi geçmiş.' : null
  },

  cvv(cvv: string) {
    return /^\d{3}$/.test(cvv) ? null : 'CVV 3 hane olmalı.'
  },
}

/** Baştan başlayarak birer atlanan rakamlar ikiyle çarpılır; toplam 10'un katı olmalıdır. */
function passesLuhn(digits: string): boolean {
  let sum = 0
  for (let index = 0; index < digits.length; index++) {
    const digit = Number(digits[index]) * (index % 2 === 0 ? 2 : 1)
    sum += digit > 9 ? digit - 9 : digit
  }
  return sum % 10 === 0
}
