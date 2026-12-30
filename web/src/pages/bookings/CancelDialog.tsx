import { useEffect, useRef, useState, type ReactNode } from 'react'
import { cancelBooking, cancelBookingAsStaff, loadBooking, type BookingDetail } from '../../api/bookings'
import { ApiError, hasCode } from '../../api/errors'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { TextAreaField } from '../../components/fields'
import { money, slotTime } from '../../format/formats'

const MAX_REASON = 500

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
  return (
    <CancelConfirm
      {...props}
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
      request={() => cancelBooking(booking.id)}
    />
  )
}

/** Sahibin, çalışanın ve yöneticinin gerekçe yazarak iptali (FR-42, FR-69). */
export function StaffCancelDialog(props: Props) {
  const { booking } = props
  const [reason, setReason] = useState('')
  const [reasonError, setReasonError] = useState<string>()
  const field = useRef<HTMLTextAreaElement>(null)

  useEffect(() => field.current?.focus(), [])

  const showReasonError = (text: string) => {
    setReasonError(text)
    field.current?.focus()
  }

  return (
    <CancelConfirm
      {...props}
      text={`${booking.pitchName}, ${slotTime(booking.startsAt)}`}
      info={
        booking.source === 'APP'
          ? `Oyuncuya ${money(booking.price)} iade edilir ve bildirim gider.`
          : 'Telefon rezervasyonunda uygulamadan iade yapılmaz.'
      }
      check={() => {
        if (reason.trim() !== '') return true
        showReasonError('Gerekçeyi yaz.')
        return false
      }}
      onRejected={(error) => {
        const text = error.fieldErrors.reason
        if (text === undefined) return false
        showReasonError(text)
        return true
      }}
      request={() => cancelBookingAsStaff(booking.id, reason.trim())}
    >
      <div className="cancel-reason">
        <TextAreaField
          ref={field}
          name="reason"
          label="Gerekçe"
          placeholder="Neden iptal ediyorsun?"
          maxLength={MAX_REASON}
          value={reason}
          onChange={(text) => {
            setReason(text)
            setReasonError(undefined)
          }}
          error={reasonError}
        />
      </div>
    </CancelConfirm>
  )
}

interface ConfirmProps extends Props {
  text: ReactNode
  info: ReactNode
  children?: ReactNode
  request: () => Promise<BookingDetail>
  /** `false` döndürürse istek gönderilmez. */
  check?: () => boolean
  /** Hatayı alanında gösterdiyse `true` döndürür. */
  onRejected?: (error: ApiError) => boolean
}

function CancelConfirm({ booking, onDone, onClose, request, check, onRejected, children, ...rest }: ConfirmProps) {
  const failed = useRef(false)

  const cancel = async () => {
    if (check?.() === false) return
    try {
      onDone(await cancelOrLoad(booking.id, request))
    } catch (error) {
      failed.current = true
      if (error instanceof ApiError && onRejected?.(error)) return
      throw error
    }
  }

  return (
    <ConfirmDialog
      {...rest}
      title="Rezervasyonu iptal et"
      confirmLabel="İptal et"
      cancelLabel="Vazgeç"
      errorTexts={errorTexts}
      onConfirm={cancel}
      onCancel={() => onClose(failed.current)}
    >
      {children}
    </ConfirmDialog>
  )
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
