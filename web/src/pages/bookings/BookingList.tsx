import { Calendar, Star } from 'lucide-react'
import { useEffect } from 'react'
import type { BookingCardData } from '../../api/bookings'
import { usePagedList } from '../../api/usePagedList'
import { BookingCard } from '../../components/BookingCard'
import { PagedList } from '../../components/PagedList'
import { Stars } from '../../components/ReviewCard'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { Tag } from '../../components/Tag'
import { useOnReturn } from '../../routing/useOnReturn'
import type { UserRole } from '../../session/user'
import { bookingsPath, type BookingTab } from './bookingTabs'

const emptyTexts: Record<BookingTab, { title: string; text: string }> = {
  upcoming: {
    title: 'Gelecek rezervasyonun yok',
    text: "Sahalar'dan boş bir saat seçip yerini ayırtabilirsin.",
  },
  past: { title: 'Geçmiş rezervasyonun yok', text: 'Oynadığın maçlar burada görünür.' },
  cancelled: {
    title: 'İptal edilmiş rezervasyonun yok',
    text: 'İptal edilen rezervasyonlar ve iadeleri burada görünür.',
  },
}

interface Props {
  tab: BookingTab
  /** Ayrıntısı açık olan rezervasyon. */
  selectedId: number | null
  /** Ayrıntı listenin yanında açılıyor. */
  wide: boolean
  /** Ayrıntısı açıkken iptal edildiği görülen rezervasyon; Gelecek sekmesinden kalkar. */
  cancelledId: number | null
  /** Ayrıntısı açıkken değerlendirildiği görülen rezervasyon; kartında puanı görünür. */
  reviewed: { id: number; rating: number } | null
}

/** Seçili sekmenin rezervasyonları (FR-31). */
export function BookingList({ tab, selectedId, wide, cancelledId, reviewed }: Props) {
  const bookings = usePagedList<BookingCardData>('/api/bookings', { tab: tab.toUpperCase() })
  useOnReturn(() => void bookings.refresh())

  useEffect(() => {
    if (cancelledId !== null && tab === 'upcoming') bookings.remove(cancelledId)
    // Yalnız yeni bir iptalde bakılır
  }, [cancelledId])

  useEffect(() => {
    const booking = bookings.dataNow()?.items.find(({ id }) => id === reviewed?.id)
    if (reviewed === null || booking === undefined || booking.rating === reviewed.rating) return
    bookings.replace({ ...booking, rating: reviewed.rating, reviewable: false })
    // Yalnız yeni bir değerlendirmede bakılır
  }, [reviewed])

  return (
    <div className="bookings-list">
      <PagedList
        list={bookings}
        skeleton={Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} height={86} />
        ))}
        empty={<StatusView testId="empty" icon={Calendar} {...emptyTexts[tab]} />}
      >
        {(booking) => (
          <BookingCard
            businessName={booking.businessName}
            pitchName={booking.pitchName}
            districtName={booking.districtName}
            startsAt={booking.startsAt}
            price={booking.price}
            link={{ to: bookingsPath(tab, booking.id), state: wide ? { keepScroll: true } : undefined }}
            current={booking.id === selectedId}
            tag={tagOf(booking)}
            extra={ratingOf(booking)}
            testId={`booking-${booking.id}`}
          />
        )}
      </PagedList>
    </div>
  )
}

/** Verilen puan; puan verilmediyse ve verilebiliyorsa "Değerlendir". */
function ratingOf({ rating, reviewable }: BookingCardData) {
  if (rating !== null) return <Stars count={rating} size={12} />
  if (!reviewable) return undefined
  return (
    <span className="booking-reviewable">
      <Star size={14} fill="currentColor" aria-hidden />
      Değerlendir
    </span>
  )
}

function tagOf({ cancelledByRole, adStatus }: BookingCardData) {
  if (cancelledByRole !== null) {
    return <Tag tone={cancelledByRole === 'PLAYER' ? 'neutral' : 'negative'}>{cancelledTexts[cancelledByRole]}</Tag>
  }
  if (adStatus === 'OPEN') return <Tag tone="positive">İlan açık</Tag>
  if (adStatus === 'FULL') return <Tag tone="neutral">İlan doldu</Tag>
  return undefined
}

const cancelledTexts: Record<UserRole, string> = {
  PLAYER: 'Sen iptal ettin',
  OWNER: 'İşletme iptal etti',
  EMPLOYEE: 'İşletme iptal etti',
  ADMIN: 'Yönetici iptal etti',
}
