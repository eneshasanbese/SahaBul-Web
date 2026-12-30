import { Calendar, Phone, X } from 'lucide-react'
import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { loadBooking, type BookingDetail } from '../../api/bookings'
import { isNotFound } from '../../api/errors'
import { useLiveLoad } from '../../api/useLiveLoad'
import { ErrorView } from '../../components/ErrorView'
import { InfoCard, type Info } from '../../components/InfoCard'
import { PageHeader } from '../../components/PageHeader'
import { DangerRow, RowCard, RowExternalLink } from '../../components/RowCard'
import { StatusView } from '../../components/StatusView'
import { dateText, dayDate, hourRange, money, phoneText } from '../../format/formats'
import { turkeyDay, turkeyHour, turkeyToday } from '../../format/hourOptions'
import { homePaths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { visitorOf } from '../../routing/visitor'
import { useSession } from '../../session/SessionProvider'
import { BookingHeading, BookingSkeleton } from './BookingHeading'
import { StaffCancelDialog } from './CancelDialog'

/** Ekran 12, işletme ve yönetici için: müşterinin bilgisi ve gerekçeyle iptal. Takvimden açılır. */
export function StaffBookingPage({ id }: { id: number | null }) {
  const { user } = useSession()
  const navigate = useNavigate()
  const opened = useLocation().key === 'default'
  return (
    <div className="staff-booking">
      <PageHeader
        title="Rezervasyon"
        onBack={() => void (opened ? navigate(homePaths[visitorOf(user)]) : navigate(-1))}
      />
      {id === null ? <MissingBooking /> : <StaffBooking key={id} id={id} />}
    </div>
  )
}

function StaffBooking({ id }: { id: number }) {
  const booking = useLiveLoad(`booking ${id}`, () => loadBooking(id))
  const [asking, setAsking] = useState(false)
  useOnReturn(booking.refresh)

  const { load } = booking
  if (load.status === 'loading') return <BookingSkeleton />
  if (load.status === 'error') {
    if (isNotFound(load.error)) return <MissingBooking />
    return <ErrorView error={load.error} onRetry={booking.reload} />
  }

  const { data } = load
  const { startsAt, customer } = data
  const price = money(data.price)
  return (
    <>
      <div className="booking-detail" data-testid="booking-detail">
        <BookingHeading booking={data} />
        <InfoCard
          items={[
            { name: 'date', label: 'Tarih', value: dayDate(turkeyDay(startsAt)) },
            { name: 'hour', label: 'Saat', value: hourRange(turkeyHour(startsAt)) },
            { name: 'price', label: 'Tutar', value: data.source === 'PHONE' ? `${price}, tesiste ödenir` : price },
          ]}
        />
        {customer !== null && (
          <>
            <h3 className="section-title">Müşteri</h3>
            <InfoCard items={customerInfo(data, customer)} />
            <RowCard>
              <RowExternalLink
                icon={Phone}
                label={phoneText(customer.phone)}
                href={`tel:${customer.phone}`}
                testId="call"
              />
            </RowCard>
          </>
        )}
        {data.cancellable && (
          <RowCard>
            <DangerRow
              icon={X}
              label="Rezervasyonu iptal et"
              onClick={() => setAsking(true)}
              testId="cancel-booking"
            />
          </RowCard>
        )}
      </div>
      {asking && data.status !== 'CANCELLED' && (
        <StaffCancelDialog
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
    </>
  )
}

function customerInfo(booking: BookingDetail, customer: NonNullable<BookingDetail['customer']>): Info[] {
  const { fullName, enteredByName } = customer
  const { cancellation } = booking
  const items: Info[] = [
    { name: 'customer', label: 'Ad soyad', value: fullName },
    {
      name: 'source',
      label: 'Kaynak',
      value: booking.source === 'PHONE' ? `Telefon, ${enteredByName} girdi` : 'Uygulama, kartla ödendi',
    },
  ]
  if (cancellation !== null) {
    const day = dateText(turkeyDay(cancellation.cancelledAt), turkeyToday())
    items.push({ name: 'canceller', label: 'İptal eden', value: `${cancellation.name}, ${day}` })
    if (cancellation.reason !== null) {
      items.push({ name: 'reason', label: 'Gerekçe', value: cancellation.reason, freeText: true })
    }
  }
  return items
}

function MissingBooking() {
  return (
    <StatusView
      testId="booking-missing"
      icon={Calendar}
      title="Rezervasyon bulunamadı"
      text="Rezervasyonları takvimden açabilirsin."
    />
  )
}
