import { useRef } from 'react'
import { cancelBooking, loadBooking, type BookingDetail } from '../../api/bookings'
import { ApiError } from '../../api/errors'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { dayDate, hourRange, money } from '../../format/formats'
import { turkeyDay, turkeyHour } from '../../format/hourOptions'

const errorTexts = { CANCEL_WINDOW_CLOSED: 'Maça 3 saatten az kaldığı için iptal edilemez.' }

interface Props {
  booking: BookingDetail
  /** İptal edilmiş rezervasyonla çağrılır. */
  onDone: (booking: BookingDetail) => void
  /** `failed`: en az bir istek hata aldı; rezervasyonun son hâli bilinmiyor. */
  onClose: (failed: boolean) => void
}

/** Oyuncunun iptal onayı (FR-41). */
export function CancelDialog({ booking, onDone, onClose }: Props) {
  const failed = useRef(false)

  const cancel = async () => {
    try {
      onDone(await cancelOrLoad(booking.id))
    } catch (error) {
      failed.current = true
      throw error
    }
  }

  return (
    <ConfirmDialog
      title="Rezervasyonu iptal et"
      text={
        <>
          {booking.businessName} · {booking.pitchName}
          <br />
          {dayDate(turkeyDay(booking.startsAt))}, {hourRange(turkeyHour(booking.startsAt))}
        </>
      }
      info={
        <>
          Ücretin tamamı, <strong>{money(booking.price)}</strong>, kartına iade edilir.
          {booking.ad !== null && ' Açık ilanın kapanır; katılan oyunculara bildirim gider.'}
        </>
      }
      confirmLabel="İptal et"
      cancelLabel="Vazgeç"
      errorTexts={errorTexts}
      onConfirm={cancel}
      onCancel={() => onClose(failed.current)}
    />
  )
}

/** Önceki isteğin cevabı yolda kaybolduysa veya işletme iptal ettiyse rezervasyonun son hâli okunur. */
async function cancelOrLoad(id: number): Promise<BookingDetail> {
  try {
    return await cancelBooking(id)
  } catch (error) {
    if (error instanceof ApiError && error.code === 'BOOKING_ALREADY_CANCELLED') return loadBooking(id)
    throw error
  }
}
