import type { BookingDetail } from '../../api/bookings'
import { Skeleton } from '../../components/Skeleton'
import { Tag } from '../../components/Tag'

/** Rezervasyonun durumu, işletmesi ve sahası. */
export function BookingHeading({ booking }: { booking: BookingDetail }) {
  return (
    <div>
      <StatusTag booking={booking} />
      <h2 className="booking-detail-title">{booking.businessName}</h2>
      <p className="booking-detail-subtitle">
        {booking.pitchName} · {booking.districtName}, {booking.provinceName}
      </p>
    </div>
  )
}

function StatusTag({ booking }: { booking: BookingDetail }) {
  if (booking.status === 'CANCELLED') return <Tag tone="negative" testId="status">İptal edildi</Tag>
  if (booking.ended) return <Tag tone="neutral" testId="status">Oynandı</Tag>
  return <Tag tone="positive" testId="status">Kesinleşti</Tag>
}

export function BookingSkeleton() {
  return (
    <div className="booking-detail" role="status" aria-label="Yükleniyor" data-testid="booking-loading">
      <Skeleton height={22} width={90} radius={6} />
      <Skeleton height={26} width={200} radius={6} />
      <Skeleton height={140} />
      <Skeleton height={97} />
    </div>
  )
}
