import type { AdCardData } from './ads'
import { api } from './client'
import type { PitchReview, ReviewReply } from './pitches'

/** Şikâyet edilen içeriğin türü. */
export type ComplaintType = 'REVIEW' | 'REPLY' | 'AD'
export type ComplaintReason = 'INSULT' | 'SPAM' | 'MISLEADING' | 'OTHER'
export type ComplaintResult = 'CONTENT_REMOVED' | 'REJECTED'

interface Complaint {
  id: number
  type: ComplaintType
  reason: ComplaintReason
  reporterName: string
  createdAt: string
  /** Bekleyen şikâyette `null`. */
  result: ComplaintResult | null
  resolvedAt: string | null
  businessName: string
}

/** Yöneticinin listesindeki şikâyet. */
export interface ComplaintCardData extends Complaint {
  /** İçeriği yazan; işletme cevabında işletmenin adı. */
  authorName: string
  /** Yorum, cevap veya ilanın notu; notsuz ilanda `null`. */
  text: string | null
  /** Yalnız ilanda dolu: maçın başlangıcı. */
  startsAt: string | null
}

/** Şikâyetin ayrıntısı; kaldırılmış içerik de gelir (FR-63). */
export interface ComplaintDetail extends Complaint {
  description: string | null
  pitchName: string
  /** Yorum ve cevap şikâyetinde dolu; cevapları gelmez. */
  review: PitchReview | null
  /** Yalnız cevap şikâyetinde dolu. */
  reply: ReviewReply | null
  /** Yalnız ilan şikâyetinde dolu. */
  ad: { ownerName: string; note: string | null; card: AdCardData } | null
  /** Aynı içeriğin bekleyen diğer şikâyetleri. */
  otherPendingCount: number
  /** Yorumun cevaplarına gelmiş bekleyen şikâyetler. */
  replyPendingCount: number
}

const contentPaths: Record<ComplaintType, string> = {
  REVIEW: '/api/reviews',
  REPLY: '/api/replies',
  AD: '/api/ads',
}

/** Yorumu, cevabı veya ilanı şikâyet eder (FR-62). Yeniden gönderilirse ilk şikâyet kalır. */
export const sendComplaint = (type: ComplaintType, contentId: number, reason: ComplaintReason, description: string) =>
  api.post(`${contentPaths[type]}/${contentId}/complaints`, { reason, description })

export const loadComplaint = (id: number) => api.get<ComplaintDetail>(`/api/admin/complaints/${id}`)

export const rejectComplaint = (id: number) => api.post(`/api/admin/complaints/${id}/reject`)

/** Şikâyet edilen içeriği kaldırır; bununla kapanan bütün şikâyetlerin kimliklerini döndürür. */
export const removeContent = async (id: number) =>
  (await api.post<{ closedComplaintIds: number[] }>(`/api/admin/complaints/${id}/remove-content`)).closedComplaintIds

export const countPendingComplaints = async () =>
  (await api.get<{ count: number }>('/api/admin/complaints/pending-count')).count
