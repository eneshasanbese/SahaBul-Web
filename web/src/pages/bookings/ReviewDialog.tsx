import { useRef, useState, type FormEvent } from 'react'
import { reviewBooking, type BookingDetail } from '../../api/bookings'
import { ApiError, dialogErrorText } from '../../api/errors'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { TextAreaField } from '../../components/fields'
import { StarPicker } from '../../components/StarPicker'
import { dayDate } from '../../format/formats'
import { turkeyDay } from '../../format/hourOptions'
import { useForm } from '../../forms/useForm'

const MAX_COMMENT = 500

interface Props {
  booking: BookingDetail
  /** Değerlendirilmiş rezervasyonla çağrılır. */
  onDone: (booking: BookingDetail) => void
  /** `failed`: en az bir istek hata aldı; değerlendirme yine de kaydedilmiş olabilir. */
  onClose: (failed: boolean) => void
}

/** Oynanan maça puan ve yorum (FR-45). */
export function ReviewDialog({ booking, onDone, onClose }: Props) {
  const [rating, setRating] = useState<number | null>(null)
  const [comment, setComment] = useState('')
  const [errorText, setErrorText] = useState<string | null>(null)
  const failed = useRef(false)
  const { formRef, errors, busy, send, clearErrors } = useForm()

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setErrorText(null)
    const text = comment.trim()
    void send({
      checks: { rating: rating === null ? 'Puan seç.' : null, comment: text === '' ? 'Yorumunu yaz.' : null },
      request: () => reviewBooking(booking.id, rating!, text),
      onSuccess: onDone,
      onError: (error) => {
        failed.current = true
        if (error instanceof ApiError && Object.keys(error.fieldErrors).length > 0) return false
        setErrorText(
          dialogErrorText(error, {
            ALREADY_REVIEWED: 'Bu rezervasyonu zaten değerlendirdin.',
            REVIEW_NOT_ALLOWED: 'Bu rezervasyon değerlendirilemez.',
          }),
        )
        return true
      },
    })
  }

  return (
    <Dialog title="Değerlendir" onClose={() => !busy && onClose(failed.current)} testId="review-dialog">
      <p className="dialog-note">
        {booking.businessName} · {booking.pitchName}, {dayDate(turkeyDay(booking.startsAt))}
      </p>
      <form ref={formRef} className="dialog-form" onSubmit={submit} noValidate>
        <StarPicker
          name="rating"
          label="Puanın"
          value={rating}
          onChange={(value) => {
            setRating(value)
            clearErrors('rating')
          }}
          error={errors.rating}
        />
        <TextAreaField
          name="comment"
          label="Yorumun"
          maxLength={MAX_COMMENT}
          value={comment}
          onChange={(value) => {
            setComment(value)
            clearErrors('comment')
          }}
          error={errors.comment}
        />
        <p className="dialog-note">Gönderdikten sonra değiştiremezsin.</p>
        <DialogError text={errorText} />
        <Button type="submit" busy={busy} data-testid="submit">
          Gönder
        </Button>
      </form>
    </Dialog>
  )
}
