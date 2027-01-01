import type { Recipient } from '../../api/staff'

interface StatusText {
  text: string
  tone: 'positive' | 'neutral' | 'negative'
  /** Yeni kod gönderilebilir ve davet iptal edilebilir. */
  open: boolean
}

export const recipientStatuses: Record<Recipient['status'], StatusText> = {
  WAITING: { text: 'Bekliyor', tone: 'neutral', open: true },
  NOT_SENT: { text: 'Kod gitmedi', tone: 'negative', open: true },
  LOCKED: { text: 'Kod kilitlendi', tone: 'negative', open: true },
  ACCEPTED: { text: 'Kabul etti', tone: 'positive', open: false },
  CANCELLED: { text: 'İptal ettin', tone: 'neutral', open: false },
  EXPIRED: { text: 'Süresi doldu', tone: 'neutral', open: false },
  FULL: { text: 'Geçersiz', tone: 'neutral', open: false },
}
