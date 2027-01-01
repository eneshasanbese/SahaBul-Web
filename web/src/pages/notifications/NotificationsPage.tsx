import { Bell } from 'lucide-react'
import { useState } from 'react'
import type { AppError } from '../../api/errors'
import { markAllNotificationsRead, markNotificationRead, type NotificationData } from '../../api/notifications'
import { usePagedList } from '../../api/usePagedList'
import { useMenuBadges } from '../../components/MenuBadgeProvider'
import { PagedList } from '../../components/PagedList'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { dayName } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { visitorOf } from '../../routing/visitor'
import { useSession } from '../../session/SessionProvider'
import { NotificationCard } from './NotificationCard'
import './notifications.css'

/**
 * Bu sitede okunanlar. Sayfaya hemen geri dönülürse liste, okundu isteği bitmeden yenilenebilir; bildirim yine de
 * okunmuş görünür.
 */
const readIds = new Set<number>()

const isUnread = ({ id, read }: NotificationData) => !read && !readIds.has(id)

/** Ekran 6: Bildirimler (FR-57). Sayfanın açılması tek başına hiçbirini okunmuş yapmaz. */
export function NotificationsPage() {
  const visitor = visitorOf(useSession().user)
  const notifications = usePagedList<NotificationData>('/api/notifications')
  const { counts, refresh: refreshBadges } = useMenuBadges()
  const { showError } = useStrip()
  const [readingAll, setReadingAll] = useState(false)
  useOnReturn(() => void notifications.refresh())

  const items = notifications.load.status === 'ready' ? notifications.load.data.items : []
  // Okunmamış bildirim henüz yüklenmemiş sayfada olabilir; menünün sayısı da gelmemiş olabilir
  const hasUnread = items.length > 0 && ((counts[paths.notifications] ?? 0) > 0 || items.some(isUnread))

  /** Kaydedilemezse hata çıkmaz; liste yenilenince bildirim yine okunmamış görünür. */
  const markRead = async (notification: NotificationData) => {
    if (!isUnread(notification)) return
    readIds.add(notification.id)
    // Yeni sekmede açıldıysa bu sayfa ekranda kalır; kart hemen okunmuş görünür
    notifications.replace({ ...notification, read: true })
    try {
      await markNotificationRead(notification.id)
    } catch {
      readIds.delete(notification.id)
    }
    refreshBadges()
  }

  const markAllRead = async () => {
    setReadingAll(true)
    try {
      await markAllNotificationsRead()
      for (const { id } of notifications.dataNow()?.items ?? []) readIds.add(id)
      refreshBadges()
      void notifications.refresh()
    } catch (error) {
      showError(error as AppError, () => void markAllRead())
    } finally {
      setReadingAll(false)
    }
  }

  const today = turkeyToday()
  const dayOf = ({ createdAt }: NotificationData) => dayName(turkeyDay(createdAt), today)
  return (
    <div className="notifications-page">
      <header className="notifications-header">
        <h1 className="page-title">Bildirimler</h1>
        {hasUnread && (
          <button
            type="button"
            className="link-button"
            onClick={() => void markAllRead()}
            disabled={readingAll}
            data-testid="read-all"
          >
            Tümünü okundu say
          </button>
        )}
      </header>
      <PagedList
        list={notifications}
        skeleton={[1, 2].map((day) => (
          <div key={day} className="notifications-loading-day">
            <Skeleton height={14} width={70} radius={5} />
            <Skeleton height={74} />
            <Skeleton height={74} />
          </div>
        ))}
        empty={
          <StatusView
            testId="empty"
            icon={Bell}
            title="Henüz bildirimin yok"
            text={
              visitor === 'player'
                ? 'Rezervasyon ve ilanlarındaki gelişmeler burada görünür.'
                : 'Rezervasyonlardaki gelişmeler burada görünür.'
            }
          />
        }
      >
        {(notification, previous) => (
          <>
            {(previous === undefined || dayOf(previous) !== dayOf(notification)) && (
              <h2 className="notifications-day">{dayOf(notification)}</h2>
            )}
            <NotificationCard
              notification={notification}
              unread={isUnread(notification)}
              onOpen={() => void markRead(notification)}
            />
          </>
        )}
      </PagedList>
    </div>
  )
}
