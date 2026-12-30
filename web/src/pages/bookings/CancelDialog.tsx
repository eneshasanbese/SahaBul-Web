import { useRef } from 'react'
import { cancelBooking, cancelBookingAsStaff, loadBooking, type BookingDetail } from '../../api/bookings'
import { hasCode } from '../../api/errors'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { ReasonDialog } from '../../components/ReasonDialog'
import { money, slotTime } from '../../format/formats'

const title = 'Rezervasyonu iptal et'
const confirmLabel = 'İptal et'

const errorTexts = {
  CANCEL_WINDOW_CLOSED: 'Maça 3 saatten az kaldığı için iptal edilemez.',
  MATCH_STARTED: 'Maç başladığı için iptal edilemez.',
}

interface Props {
  booking: BookingDetail
  /** İptal edilmiş rezervasyonla çağrılır. */
  onDone: (booking: BookingDetail) => void
  /** `failed`: en az bir istek hata aldı; rezervasyonun son hâli bilinmiyor. */
  onClose: (failed: boolean) => void
}

/** Oyuncunun iptal onayı (FR-41). */
export function CancelDialog(props: Props) {
  const { booking } = props
  const { cancel, close } = useCancel(props)
  return (
    <ConfirmDialog
      title={title}
      text={
        <>
          {booking.businessName} · {booking.pitchName}
          <br />
          {slotTime(booking.startsAt)}
        </>
      }
      info={
        <>
          Ücretin tamamı, <strong>{money(booking.price)}</strong>, kartına iade edilir.
          {booking.ad !== null && ' Açık ilanın kapanır; katılan oyunculara bildirim gider.'}
        </>
      }
      confirmLabel={confirmLabel}
      cancelLabel="Vazgeç"
      errorTexts={errorTexts}
      onConfirm={() => cancel(() => cancelBooking(booking.id))}
      onCancel={close}
    />
  )
}

/** Sahibin, çalışanın ve yöneticinin gerekçe yazarak iptali (FR-42, FR-69). */
export function StaffCancelDialog(props: Props) {
  const { booking } = props
  const { cancel, close } = useCancel(props)
  return (
    <ReasonDialog
      title={title}
      text={`${booking.pitchName}, ${slotTime(booking.startsAt)}`}
      placeholder="Neden iptal ediyorsun?"
      info={
        booking.source === 'APP'
          ? `Oyuncuya ${money(booking.price)} iade edilir ve bildirim gider.`
          : 'Telefon rezervasyonunda uygulamadan iade yapılmaz.'
      }
      confirmLabel={confirmLabel}
      errorTexts={errorTexts}
      onConfirm={(reason) => cancel(() => cancelBookingAsStaff(booking.id, reason))}
      onCancel={close}
    />
  )
}

function useCancel({ booking, onDone, onClose }: Props) {
  const failed = useRef(false)

  const cancel = async (request: () => Promise<BookingDetail>) => {
    try {
      onDone(await cancelOrLoad(booking.id, request))
    } catch (error) {
      failed.current = true
      throw error
    }
  }

  return { cancel, close: () => onClose(failed.current) }
}

/** Önceki isteğin cevabı yolda kaybolduysa veya başkası iptal ettiyse rezervasyonun son hâli okunur. */
async function cancelOrLoad(id: number, request: () => Promise<BookingDetail>): Promise<BookingDetail> {
  try {
    return await request()
  } catch (error) {
    if (hasCode(error, 'BOOKING_ALREADY_CANCELLED')) return loadBooking(id)
    throw error
  }
}
