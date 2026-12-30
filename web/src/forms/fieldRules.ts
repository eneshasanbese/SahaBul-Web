/**
 * Alanların kontrolü; backend'dekiyle aynı kurallar, yazıları docs/05'tedir.
 * Hata yazısını, değer geçerliyse `null` döndürür.
 */
export const fieldRules = {
  name(name: string) {
    const length = name.trim().length
    if (length === 0) return 'Adını yaz.'
    return length > 100 ? 'Ad en çok 100 karakter olabilir.' : null
  },

  /** Telefon rezervasyonundaki müşteri. */
  customerName(name: string) {
    const length = name.trim().length
    if (length === 0) return 'Müşterinin adını yaz.'
    return length > 100 ? 'Müşterinin adı en çok 100 karakter olabilir.' : null
  },

  email(email: string) {
    const trimmed = email.trim()
    const valid = trimmed.length <= 254 && /^[^\s@]+@[^\s@.]+(\.[^\s@.]+)+$/.test(trimmed)
    return valid ? null : 'Geçerli bir e-posta yaz.'
  },

  /** Numara "+90" ile başlar. */
  phone(phone: string) {
    return /^\+905[0-9]{9}$/.test(phone) ? null : 'Cep telefonu 5 ile başlar ve 10 hanedir.'
  },

  /** Yeni belirlenen parola (FR-03). */
  newPassword(password: string) {
    const strong = password.length >= 8 && /\p{L}/u.test(password) && /[0-9]/.test(password)
    if (!strong) return 'Parola en az 8 karakter olmalı; bir harf ve bir rakam içermeli.'
    // BCrypt daha uzununu işlemez; Türkçeye özgü harf 2 bayttır
    return new TextEncoder().encode(password).length > 72 ? 'Parola çok uzun.' : null
  },

  /** Var olan parola; girişte sorulur. */
  password(password: string) {
    return password === '' ? 'Parolanı yaz.' : null
  },

  code(code: string) {
    return /^[0-9]{6}$/.test(code) ? null : '6 haneli kodu yaz.'
  },
}
