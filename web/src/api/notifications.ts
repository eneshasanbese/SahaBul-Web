import { api } from './client'

export type NotificationType =
  | 'BOOKING_CONFIRMED'
  | 'BOOKING_CANCELLED'
  | 'REFUND_ISSUED'
  | 'REVIEW_REPLIED'
  | 'JOIN_REQUEST_RECEIVED'
  | 'PARTICIPANT_LEFT'
  | 'JOIN_REQUEST_ACCEPTED'
  | 'JOIN_REQUEST_REJECTED'
  | 'PARTICIPANT_REMOVED'
  | 'AD_CANCELLED'
  | 'NEW_BOOKING'
  | 'BOOKING_CANCELLED_FOR_BUSINESS'
  | 'APPLICATION_DECIDED'
  | 'NEW_REVIEW'

/** Listedeki bildirim; başlığı ve açıklamayı backend yazar. */
export interface NotificationData {
  id: number
  type: NotificationType
  title: string
  body: string
  /** Basınca açılacak kaydın türü. */
  targetType: 'BOOKING' | 'AD' | 'REVIEW' | 'BUSINESS'
  targetId: number
  /** Yalnız yorum bildiriminde dolu. */
  pitchId: number | null
  read: boolean
  createdAt: string
}

export const countUnreadNotifications = async () =>
  (await api.get<{ count: number }>('/api/notifications/unread-count')).count

export const markNotificationRead = (id: number) => api.post(`/api/notifications/${id}/read`)

export const markAllNotificationsRead = () => api.post('/api/notifications/read-all')
