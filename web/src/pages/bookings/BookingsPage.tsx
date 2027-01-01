import { CalendarDays } from 'lucide-react'
import { useCallback, useState } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router'
import { StatusView } from '../../components/StatusView'
import { Tabs } from '../../components/Tabs'
import { useWideScreen } from '../../components/useWideScreen'
import { visitorOf } from '../../routing/visitor'
import { useSession } from '../../session/SessionProvider'
import { BookingDetailView, MissingBooking } from './BookingDetailView'
import { BookingList } from './BookingList'
import { bookingsPath, readTab, tabs, type BookingTab } from './bookingTabs'
import { StaffBookingPage } from './StaffBookingPage'
import './bookings.css'

/** Ekran 11 ve 12: Rezervasyonlarım ve Rezervasyon ayrıntısı. */
export function BookingsPage() {
  const { user } = useSession()
  const { bookingId } = useParams()
  const id = bookingId !== undefined && /^[1-9]\d{0,17}$/.test(bookingId) ? Number(bookingId) : null
  if (visitorOf(user) !== 'player') return <StaffBookingPage id={id} />
  return <PlayerBookings bookingId={bookingId} id={id} />
}

/**
 * Geniş ekranda liste solda, seçilen rezervasyon sağdadır; dar ekranda ayrıntı listenin yerine açılır. Seçili sekme
 * adreste durur. `id`, adresteki kimlik geçersizse `null`.
 */
function PlayerBookings({ bookingId, id }: { bookingId: string | undefined; id: number | null }) {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const wide = useWideScreen()
  const tab = readTab(params)
  const [cancelledId, setCancelledId] = useState<number | null>(null)
  const onCancelled = useCallback((id: number) => setCancelledId(id), [])
  const [reviewed, setReviewed] = useState<{ id: number; rating: number } | null>(null)
  const onReviewed = useCallback((id: number, rating: number) => setReviewed({ id, rating }), [])

  const detail =
    bookingId === undefined ? null : id === null ? (
      <MissingBooking tab={tab} />
    ) : (
      <BookingDetailView key={id} id={id} tab={tab} onCancelled={onCancelled} onReviewed={onReviewed} />
    )
  if (!wide && detail !== null) return detail

  const changeTab = (value: BookingTab) => void navigate(bookingsPath(value), { replace: true })
  return (
    <div className="bookings-page">
      <h1 className="page-title">Rezervasyonlarım</h1>
      <Tabs label="Rezervasyonlar" tabs={tabs} value={tab} onChange={changeTab} />
      <div className="bookings-layout">
        <BookingList tab={tab} selectedId={id} wide={wide} cancelledId={cancelledId} reviewed={reviewed} />
        {wide && (
          <aside key={bookingId} className="bookings-detail" aria-label="Rezervasyon ayrıntısı">
            {detail ?? (
              <StatusView
                testId="no-selection"
                icon={CalendarDays}
                title="Rezervasyon seçilmedi"
                text="Ayrıntısını görmek için listeden bir rezervasyon seç."
              />
            )}
          </aside>
        )}
      </div>
    </div>
  )
}
