import {
  Banknote,
  Calendar,
  Check,
  MessageCircle,
  Star,
  Store,
  UserCheck,
  UserMinus,
  UserPlus,
  UserX,
  X,
  type LucideIcon,
} from 'lucide-react'
import { generatePath, Link } from 'react-router'
import type { NotificationData, NotificationType } from '../../api/notifications'
import { timeText } from '../../format/formats'
import { paths } from '../../routing/pages'

const icons: Record<NotificationType, LucideIcon> = {
  BOOKING_CONFIRMED: Check,
  BOOKING_CANCELLED: X,
  REFUND_ISSUED: Banknote,
  REVIEW_REPLIED: MessageCircle,
  JOIN_REQUEST_RECEIVED: UserPlus,
  PARTICIPANT_LEFT: UserMinus,
  JOIN_REQUEST_ACCEPTED: UserCheck,
  JOIN_REQUEST_REJECTED: UserX,
  PARTICIPANT_REMOVED: UserMinus,
  AD_CANCELLED: X,
  NEW_BOOKING: Calendar,
  BOOKING_CANCELLED_FOR_BUSINESS: X,
  APPLICATION_DECIDED: Store,
  NEW_REVIEW: Star,
}

interface Props {
  notification: NotificationData
  unread: boolean
  onOpen: () => void
}

/** Bildirim; basınca ilgili sayfa açılır. Gününü listedeki başlık yazar. */
export function NotificationCard({ notification, unread, onOpen }: Props) {
  const { id, type, title, body, createdAt } = notification
  const Icon = icons[type]
  return (
    <Link
      to={targetPath(notification)}
      className={unread ? 'card notification notification-unread' : 'card notification'}
      onClick={onOpen}
      // Orta tuş sayfayı yeni sekmede açar
      onAuxClick={(event) => event.button === 1 && onOpen()}
      data-testid={`notification-${id}`}
    >
      <span className="notification-icon">
        <Icon size={19} aria-hidden />
      </span>
      <span className="notification-texts">
        {unread && (
          <span className="notification-unread-label" data-testid={`unread-${id}`}>
            Okunmamış
          </span>
        )}
        <strong>{title}</strong>
        <span>{body}</span>
        <time dateTime={createdAt}>{timeText(createdAt)}</time>
      </span>
    </Link>
  )
}

function targetPath({ targetType, targetId, pitchId }: NotificationData): string {
  switch (targetType) {
    case 'BOOKING':
      return generatePath(paths.booking, { bookingId: String(targetId) })
    case 'AD':
      return generatePath(paths.ad, { adId: String(targetId) })
    case 'REVIEW':
      return generatePath(paths.pitchReviews, { pitchId: String(pitchId) })
    case 'BUSINESS':
      // Onaylanmamış sahip bu adresten kendi ilk sayfasına, başvurusuna geçer
      return paths.accountBusiness
  }
}
