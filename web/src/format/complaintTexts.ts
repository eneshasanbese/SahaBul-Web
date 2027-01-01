import type { ComplaintDetail, ComplaintReason, ComplaintType } from '../api/complaints'
import { countText } from './formats'

export const typeTexts: Record<ComplaintType, string> = { REVIEW: 'Yorum', REPLY: 'Cevap', AD: 'İlan' }

/** Şikâyet penceresindeki sırasıyla. */
export const reasonTexts: Record<ComplaintReason, string> = {
  INSULT: 'Hakaret',
  SPAM: 'Spam',
  MISLEADING: 'Yanıltıcı bilgi',
  OTHER: 'Diğer',
}

const words: Record<ComplaintType, string> = { REVIEW: 'yorum', REPLY: 'cevap', AD: 'ilan' }

export const removeLabels: Record<ComplaintType, string> = {
  REVIEW: 'Yorumu kaldır',
  REPLY: 'Cevabı kaldır',
  AD: 'İlanı kaldır',
}

export const contentTitle = (type: ComplaintType) => `Şikâyet edilen ${words[type]}`

/** Aynı içeriğin bekleyen başka şikâyeti yoksa `null`. */
export function othersText({ type, otherPendingCount }: ComplaintDetail): string | null {
  if (otherPendingCount === 0) return null
  return `Bu ${words[type]} için ${countText(otherPendingCount)} şikâyet daha bekliyor.`
}

/** İçeriği kaldırma onayının açıklaması. */
export function removalText(complaint: ComplaintDetail): string {
  const closing = 1 + complaint.otherPendingCount + complaint.replyPendingCount
  const together = closing > 1 ? ` ${ownerText(complaint)} bekleyen ${countText(closing)} şikâyeti birlikte kapanır.` : ''
  return `${effectText(complaint)}${together} Bu işlem geri alınamaz.`
}

function effectText({ type, ad }: ComplaintDetail): string {
  switch (type) {
    case 'REVIEW':
      return 'Yorum ve altındaki cevaplar artık görünmez, puanı ortalamadan çıkar.'
    case 'REPLY':
      return 'Cevap artık görünmez. Yorum ve diğer cevaplar kalır.'
    case 'AD':
      return ad?.card.status === 'CLOSED'
        ? 'İlan zaten kapalı. Kaldırınca ilan sahibi, ilanın yönetici tarafından kaldırıldığını görür.'
        : 'İlan kapanır ve cevap bekleyen istekler düşer. Kabul edilmiş oyuncular maça katılmaya devam eder.'
  }
}

function ownerText({ type, replyPendingCount }: ComplaintDetail): string {
  if (type === 'REPLY') return 'Cevabın'
  if (type === 'AD') return 'İlanın'
  return replyPendingCount > 0 ? 'Yorumun ve cevaplarının' : 'Yorumun'
}

/** `closedCount`, kaldırmayla gerçekten kapanan şikâyetlerdir; onay açıkken yenisi gelmiş olabilir. */
export const removedText = (type: ComplaintType, closedCount: number) =>
  closedCount > 1
    ? `${typeTexts[type]} kaldırıldı, ${countText(closedCount)} şikâyet kapandı.`
    : `${typeTexts[type]} kaldırıldı.`
