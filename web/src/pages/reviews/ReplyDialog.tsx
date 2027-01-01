import { useEffect, useRef, useState, type FormEvent } from 'react'
import { ApiError, dialogErrorText, isNotFound } from '../../api/errors'
import { replyToReview, type PitchReview } from '../../api/pitches'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { TextAreaField } from '../../components/fields'
import { useForm } from '../../forms/useForm'

const MAX_REPLY = 500

interface Props {
  review: PitchReview
  /** Cevap işletme adıyla görünür. */
  asBusiness: boolean
  /** Yorumun yeni cevapla son hâli. */
  onSent: (review: PitchReview) => void
  /** Yorum bu arada kaldırıldı veya saha yayından kalktı. */
  onGone: () => void
  /** `failed`: en az bir istek hata aldı; cevap yine de kaydedilmiş olabilir. */
  onClose: (failed: boolean) => void
}

/** Bir yoruma cevap yazma (FR-47). */
export function ReplyDialog({ review, asBusiness, onSent, onGone, onClose }: Props) {
  const [text, setText] = useState('')
  const [errorText, setErrorText] = useState<string | null>(null)
  const failed = useRef(false)
  const field = useRef<HTMLTextAreaElement>(null)
  const { formRef, errors, busy, send, clearErrors } = useForm()

  useEffect(() => field.current?.focus(), [])

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setErrorText(null)
    const reply = text.trim()
    void send({
      checks: { text: reply === '' ? 'Cevabını yaz.' : null },
      request: () => replyToReview(review.id, reply),
      onSuccess: onSent,
      onError: (error) => {
        if (isNotFound(error)) {
          onGone()
          return true
        }
        failed.current = true
        if (error instanceof ApiError && Object.keys(error.fieldErrors).length > 0) return false
        setErrorText(dialogErrorText(error))
        return true
      },
    })
  }

  return (
    <Dialog title="Cevap yaz" onClose={() => !busy && onClose(failed.current)} testId="reply-dialog">
      <form ref={formRef} className="dialog-form" onSubmit={submit} noValidate>
        <div className="quote-box" data-testid="quote">
          <p>
            <strong>{review.authorName}</strong> {review.comment}
          </p>
        </div>
        <TextAreaField
          ref={field}
          name="text"
          label="Cevabın"
          maxLength={MAX_REPLY}
          value={text}
          onChange={(value) => {
            setText(value)
            clearErrors('text')
          }}
          error={errors.text}
        />
        {asBusiness && <p className="info-box">Cevabın, işletme adıyla ve "İşletme" etiketiyle görünür.</p>}
        <DialogError text={errorText} />
        <Button type="submit" busy={busy} data-testid="submit">
          Gönder
        </Button>
      </form>
    </Dialog>
  )
}
