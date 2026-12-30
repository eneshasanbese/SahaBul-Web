/** Yazılan tutar; okunamazsa `'invalid'`, boşsa veya 0 yazıldıysa `null`. */
export type ParsedPrice = number | 'invalid' | null

const MAX_WHOLE_DIGITS = 8
/** "1500", "1500,5" · "1500.50" · "1.500", "1.250,50" */
const FORMATS = [/^(\d+)(?:,(\d{0,2}))?$/, /^(\d+)\.(\d{1,2})$/, /^([1-9]\d{0,2}(?:\.\d{3})+)(?:,(\d{0,2}))?$/]

/** Tutar yazılan alanı okur (docs/05, Tutar yazılan alan). */
export function parsePrice(text: string): ParsedPrice {
  const trimmed = text.trim()
  if (trimmed === '') return null
  const match = FORMATS.map((format) => format.exec(trimmed)).find((result) => result !== null)
  if (!match) return 'invalid'
  const whole = Number(match[1]!.replaceAll('.', ''))
  if (String(whole).length > MAX_WHOLE_DIGITS) return 'invalid'
  const kurus = Number((match[2] ?? '').padEnd(2, '0'))
  const amount = (whole * 100 + kurus) / 100
  return amount === 0 ? null : amount
}

/** Tutarın alandaki hâli: "1500", "1250,50". */
export function priceInputText(amount: number | null): string {
  if (amount === null) return ''
  return Number.isInteger(amount) ? String(amount) : amount.toFixed(2).replace('.', ',')
}
