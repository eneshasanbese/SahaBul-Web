import { Calendar, LandPlot, Navigation, Users, X } from 'lucide-react'
import { useEffect, useState, type ReactNode } from 'react'
import { generatePath, useLocation, useNavigate } from 'react-router'
import { loadBooking, type BookingDetail } from '../../api/bookings'
import { isNotFound } from '../../api/errors'
import { useLiveLoad } from '../../api/useLiveLoad'
import { Button } from '../../components/Button'
import { ErrorView } from '../../components/ErrorView'
import { InfoCard, type Info } from '../../components/InfoCard'
import { PageHeader } from '../../components/PageHeader'
import { ReviewCard } from '../../components/ReviewCard'
import { DangerRow, RowCard, RowExternalLink, RowLink } from '../../components/RowCard'
import { StatusView } from '../../components/StatusView'
import { useWideScreen } from '../../components/useWideScreen'
import { dateText, dayDate, hourRange, mapUrl, money } from '../../format/formats'
import { turkeyDay, turkeyHour, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { useRememberedScroll } from '../../routing/useRememberedScroll'
import type { UserRole } from '../../session/user'
import { BookingHeading, BookingSkeleton } from './BookingHeading'
import { bookingsPath, type BookingTab } from './bookingTabs'
import { CancelDialog } from './CancelDialog'
import { ReviewDialog } from './ReviewDialog'

interface Props {
  id: number
  /** Listenin seçili sekmesi; geri dönülecek yer. */
  tab: BookingTab
  /** Rezervasyonun iptal edilmiş olduğu görülünce çağrılır. */
  onCancelled: (id: number) => void
  /** Rezervasyonun değerlendirilmiş olduğu görülünce çağrılır. */
  onReviewed: (id: number, rating: number) => void
}

/** Ekran 12: oyuncunun tek bir rezervasyonu, iptali ve değerlendirmesi. */
export function BookingDetailView({ id, tab, onCancelled, onReviewed }: Props) {
  const booking = useLiveLoad(`booking ${id}`, () => loadBooking(id))
  const [dialog, setDialog] = useState<'cancel' | 'review' | null>(null)
  useRememberedScroll()
  useOnReturn(booking.refresh)

  const { load } = booking
  const cancelled = load.status === 'ready' && load.data.status === 'CANCELLED'
  useEffect(() => {
    if (cancelled) onCancelled(id)
  }, [cancelled, id, onCancelled])
  const rating = load.status === 'ready' ? load.data.review?.rating : undefined
  useEffect(() => {
    if (rating !== undefined) onReviewed(id, rating)
  }, [rating, id, onReviewed])

  if (load.status === 'loading') {
    return (
      <Frame tab={tab}>
        <BookingSkeleton />
      </Frame>
    )
  }
  if (load.status === 'error') {
    if (isNotFound(load.error)) return <MissingBooking tab={tab} />
    return (
      <Frame tab={tab}>
        <ErrorView error={load.error} onRetry={booking.reload} />
      </Frame>
    )
  }

  const { data } = load
  const finish = (result: BookingDetail) => {
    setDialog(null)
    booking.setData(() => result)
  }
  const close = (failed: boolean) => {
    setDialog(null)
    // Bağlantı koptuğunda işlem gerçekleşmiş olabilir
    if (failed) booking.refresh()
  }
  return (
    <Frame tab={tab}>
      <div className="booking-detail" data-testid="booking-detail">
        <BookingHeading booking={data} />
        {cancelled ? (
          <CancelledInfo booking={data} />
        ) : (
          <ConfirmedInfo booking={data} onCancel={() => setDialog('cancel')} onReview={() => setDialog('review')} />
        )}
      </div>
      {dialog === 'cancel' && !cancelled && <CancelDialog booking={data} onDone={finish} onClose={close} />}
      {dialog === 'review' && data.reviewable && <ReviewDialog booking={data} onDone={finish} onClose={close} />}
    </Frame>
  )
}

interface ConfirmedInfoProps {
  booking: BookingDetail
  onCancel: () => void
  onReview: () => void
}

/** Gelecek, süren veya oynanmış maç. */
function ConfirmedInfo({ booking, onCancel, onReview }: ConfirmedInfoProps) {
  const { pitchId, startsAt, address, districtName, provinceName, ended, review, reviewable } = booking
  return (
    <>
      <InfoCard
        items={[
          { name: 'date', label: 'Tarih', value: dayDate(turkeyDay(startsAt)) },
          { name: 'hour', label: 'Saat', value: hourRange(turkeyHour(startsAt)) },
          { name: 'price', label: 'Tutar', value: money(booking.price) },
        ]}
      />
      <RowCard>
        <PitchRow pitchId={pitchId} />
        {!ended && (
          <RowExternalLink
            icon={Navigation}
            label="Yol tarifi"
            href={mapUrl(address, districtName, provinceName)}
            testId="directions"
          />
        )}
      </RowCard>
      <AdRow booking={booking} />
      {!ended && (
        <div className="booking-cancel">
          <p className="booking-note" data-testid="cancel-note">
            {cancelNote(booking)}
          </p>
          {booking.cancellable && (
            <RowCard>
              <DangerRow icon={X} label="Rezervasyonu iptal et" onClick={onCancel} testId="cancel-booking" />
            </RowCard>
          )}
        </div>
      )}
      {reviewable && (
        <>
          <p className="info-box">Maç nasıldı? Puanın ve yorumun diğer oyunculara yol gösterir.</p>
          <Button onClick={onReview} data-testid="review">
            Değerlendir
          </Button>
        </>
      )}
      {review !== null && (
        <>
          <h3 className="section-title">Değerlendirmen</h3>
          <ReviewCard review={review} today={turkeyToday()} />
        </>
      )}
    </>
  )
}

/** Açık veya dolmuş ilan; ilan yoksa ve açılabiliyorsa ilan açma (FR-48). */
function AdRow({ booking: { id, ad, adAllowed } }: { booking: BookingDetail }) {
  if (ad !== null) {
    return (
      <RowCard>
        <RowLink
          icon={Users}
          label="İlanım"
          value={ad.status === 'FULL' ? 'Doldu' : `Açık · ${ad.openCount} yer`}
          to={generatePath(paths.ad, { adId: String(ad.id) })}
          testId="open-ad"
        />
      </RowCard>
    )
  }
  if (!adAllowed) return null
  return (
    <RowCard>
      <RowLink
        icon={Users}
        label="İlan açıp oyuncu ara"
        to={generatePath(paths.newAd, { bookingId: String(id) })}
        testId="new-ad"
      />
    </RowCard>
  )
}

function cancelNote({ cancellable, started }: BookingDetail): string {
  if (cancellable) return 'Maça 3 saat kalana kadar iptal edersen ücretin tamamı iade edilir.'
  if (started) return 'Maç oynanıyor, artık iptal edilemez.'
  return 'Maça 3 saatten az kaldığı için iptal edilemez.'
}

/** İptal eden kişinin oyuncuya gösterilen adı; işletmede kimin iptal ettiği yazmaz. */
const cancellers: Record<UserRole, string> = {
  PLAYER: 'Sen',
  OWNER: 'İşletme',
  EMPLOYEE: 'İşletme',
  ADMIN: 'Yönetici',
}

function CancelledInfo({ booking }: { booking: BookingDetail }) {
  const { startsAt, cancellation, refund, pitchId } = booking
  const today = turkeyToday()
  const items: Info[] = [
    {
      name: 'time',
      label: 'Tarih ve saat',
      value: `${dayDate(turkeyDay(startsAt))} · ${hourRange(turkeyHour(startsAt))}`,
    },
  ]
  if (cancellation !== null) {
    const cancelledDay = dateText(turkeyDay(cancellation.cancelledAt), today)
    items.push({ name: 'canceller', label: 'İptal eden', value: `${cancellers[cancellation.role]}, ${cancelledDay}` })
    if (cancellation.reason !== null) {
      items.push({ name: 'reason', label: 'Gerekçe', value: cancellation.reason, freeText: true })
    }
  }
  return (
    <>
      <InfoCard items={items} />
      {refund !== null && (
        <>
          <h3 className="section-title">İade</h3>
          <InfoCard
            items={[
              { name: 'refund-amount', label: 'İade tutarı', value: money(refund.amount) },
              { name: 'refund-date', label: 'İade tarihi', value: dateText(turkeyDay(refund.refundedAt), today) },
            ]}
          />
        </>
      )}
      <RowCard>
        <PitchRow pitchId={pitchId} />
      </RowCard>
    </>
  )
}

function PitchRow({ pitchId }: { pitchId: number }) {
  return <RowLink icon={LandPlot} label="Saha sayfası" to={`${paths.pitches}/${pitchId}`} testId="open-pitch" />
}

/** Rezervasyon yok, başkasının veya ödemesi tamamlanmamış. */
export function MissingBooking({ tab }: { tab: BookingTab }) {
  return (
    <Frame tab={tab}>
      <StatusView
        testId="booking-missing"
        icon={Calendar}
        title="Rezervasyon bulunamadı"
        text="Rezervasyonlarını listeden açabilirsin."
      />
    </Frame>
  )
}

/** Dar ekranda ayrıntı ayrı bir sayfadır; üstünde geri düğmesi ve başlık durur. */
function Frame({ tab, children }: { tab: BookingTab; children: ReactNode }) {
  const wide = useWideScreen()
  const navigate = useNavigate()
  const opened = useLocation().key === 'default'
  if (wide) return children
  return (
    <div className="booking-detail-page">
      <PageHeader title="Rezervasyon" onBack={() => void (opened ? navigate(bookingsPath(tab)) : navigate(-1))} />
      {children}
    </div>
  )
}
