import type { AdRow, AdStatus, JoinRequestStatus, PlayerLevel, PlayerPosition } from '../../api/ads'
import { Tag } from '../../components/Tag'
import { money } from '../../format/formats'

export const positionTexts: Record<PlayerPosition, string> = {
  GOALKEEPER: 'Kaleci',
  DEFENDER: 'Defans',
  MIDFIELDER: 'Orta saha',
  FORWARD: 'Forvet',
  ANY: 'Fark etmez',
}

export const levelTexts: Record<PlayerLevel, string> = {
  BEGINNER: 'Başlangıç',
  INTERMEDIATE: 'Orta',
  ADVANCED: 'İyi',
}

export const positions = Object.keys(positionTexts) as PlayerPosition[]
export const levels = Object.keys(levelTexts) as PlayerLevel[]

/** "Forvet · İyi" */
export const rowText = ({ position, level }: Pick<AdRow, 'position' | 'level'>) =>
  `${positionTexts[position]} · ${levelTexts[level]}`

/** "150 TL" veya "Ücretsiz" (FR-49) */
export const feeText = (fee: number) => (fee === 0 ? 'Ücretsiz' : money(fee))

/** "kişi başı 150 TL" veya "Ücretsiz" */
export const feePerPersonText = (fee: number) => (fee === 0 ? feeText(fee) : `kişi başı ${money(fee)}`)

export function AdTag({ status }: { status: AdStatus }) {
  return (
    <Tag tone={status === 'OPEN' ? 'positive' : 'neutral'} testId="status">
      {{ OPEN: 'Açık', FULL: 'Doldu', CLOSED: 'Kapandı' }[status]}
    </Tag>
  )
}

const requestTags: Record<JoinRequestStatus, { tone: 'positive' | 'neutral' | 'negative'; text: string }> = {
  PENDING: { tone: 'neutral', text: 'Cevap bekliyor' },
  ACCEPTED: { tone: 'positive', text: 'Kabul edildi' },
  REJECTED: { tone: 'negative', text: 'Reddedildi' },
  REMOVED: { tone: 'negative', text: 'Çıkarıldın' },
  WITHDRAWN: { tone: 'neutral', text: 'Geri çektin' },
  LEFT: { tone: 'neutral', text: 'Vazgeçtin' },
  DROPPED: { tone: 'neutral', text: 'Sona erdi' },
}

export function RequestTag({ status, matchCancelled }: { status: JoinRequestStatus; matchCancelled: boolean }) {
  const { tone, text } =
    status === 'ACCEPTED' && matchCancelled
      ? { tone: 'negative' as const, text: 'Maç iptal edildi' }
      : requestTags[status]
  return (
    <Tag tone={tone} testId="request-status">
      {text}
    </Tag>
  )
}
