import { Calendar, LandPlot, Navigation, X } from 'lucide-react'
import { useEffect, useState, type ReactNode } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { loadBooking, type BookingDetail } from '../../api/bookings'
import { isNotFound } from '../../api/errors'
import { useLiveLoad } from '../../api/useLiveLoad'
import { ErrorView } from '../../components/ErrorView'
import { InfoCard, type Info } from '../../components/InfoCard'
import { PageHeader } from '../../components/PageHeader'
import { ReviewCard } from '../../components/ReviewCard'
import { DangerRow, RowCard, RowExternalLink, RowLink } from '../../components/RowCard'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { Tag } from '../../components/Tag'
import { useWideScreen } from '../../components/useWideScreen'
import { dateText, dayDate, hourRange, mapUrl, money } from '../../format/formats'
import { turkeyDay, turkeyHour, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { useRememberedScroll } from '../../routing/useRememberedScroll'
import type { UserRole } from '../../session/user'
import { bookingsPath, type BookingTab } from './bookingTabs'
import { CancelDialog } from './CancelDialog'

interface Props {
  id: number
  /** Listenin seçili sekmesi; geri dönülecek yer. */
  tab: BookingTab
  /** Rezervasyonun iptal edilmiş olduğu görülünce çağrılır. */
  onCancelled: (id: number) => void
}

/** Ekran 12: oyuncunun tek bir rezervasyonu ve iptali. */
export function BookingDetailView({ id, tab, onCancelled }: Props) {
  const booking = useLiveLoad(`booking ${id}`, () => loadBooking(id))
  const [asking, setAsking] = useState(false)
  useRememberedScroll()
  useOnReturn(booking.refresh)

  const { load } = booking
  const cancelled = load.status === 'ready' && load.data.status === 'CANCELLED'
  useEffect(() => {
    if (cancelled) onCancelled(id)
  }, [cancelled, id, onCancelled])

  if (load.status === 'loading') {
    return (
      <Frame tab={tab}>
        <div className="booking-detail" role="status" aria-label="Yükleniyor" data-testid="booking-loading">
          <Skeleton height={22} width={90} radius={6} />
          <Skeleton height={26} width={200} radius={6} />
          <Skeleton height={140} />
          <Skeleton height={97} />
        </div>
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
  return (
    <Frame tab={tab}>
      <div className="booking-detail" data-testid="booking-detail">
        <div>
          <StatusTag booking={data} />
          <h2 className="booking-detail-title">{data.businessName}</h2>
          <p className="booking-detail-subtitle">
            {data.pitchName} · {data.districtName}, {data.provinceName}
          </p>
        </div>
        {cancelled ? (
          <CancelledInfo booking={data} />
        ) : (
          <ConfirmedInfo booking={data} onCancel={() => setAsking(true)} />
        )}
      </div>
      {asking && !cancelled && (
        <CancelDialog
          booking={data}
          onDone={(result) => {
            setAsking(false)
            booking.setData(() => result)
          }}
          onClose={(failed) => {
            setAsking(false)
            // Bağlantı koptuğunda iptal gerçekleşmiş olabilir
            if (failed) booking.refresh()
          }}
        />
      )}
    </Frame>
  )
}

function StatusTag({ booking }: { booking: BookingDetail }) {
  if (booking.status === 'CANCELLED') return <Tag tone="negative" testId="status">İptal edildi</Tag>
  if (booking.ended) return <Tag tone="neutral" testId="status">Oynandı</Tag>
  return <Tag tone="positive" testId="status">Kesinleşti</Tag>
}

/** Gelecek, süren veya oynanmış maç. */
function ConfirmedInfo({ booking, onCancel }: { booking: BookingDetail; onCancel: () => void }) {
  const { pitchId, startsAt, address, districtName, provinceName, ended, review } = booking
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
      {review !== null && (
        <>
          <h3 className="section-title">Değerlendirmen</h3>
          <ReviewCard review={review} today={turkeyToday()} />
        </>
      )}
    </>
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
