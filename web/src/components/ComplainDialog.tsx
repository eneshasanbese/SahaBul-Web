import { useRef, useState, type FormEvent } from 'react'
import { sendComplaint, type ComplaintReason, type ComplaintType } from '../api/complaints'
import { ApiError, dialogErrorText, hasCode, isNotFound, type AppError } from '../api/errors'
import { reasonTexts } from '../format/complaintTexts'
import { useForm } from '../forms/useForm'
import { Button } from './Button'
import { Dialog } from './Dialog'
import { DialogError } from './DialogError'
import { TextAreaField } from './fields'
import { OptionRows } from './OptionRows'

const MAX_DESCRIPTION = 300

const reasons = (Object.keys(reasonTexts) as ComplaintReason[]).map((value) => ({ value, label: reasonTexts[value] }))

interface Props {
  type: ComplaintType
  contentId: number
  onSent: () => void
  /** İçerik bu arada kaldırıldı veya kişiye kapandı. */
  onGone: (error: AppError) => void
  /** `failed`: en az bir istek hata aldı; şikâyet yine de kaydedilmiş olabilir. */
  onClose: (failed: boolean) => void
}

/** Yorumu, cevabı veya ilanı şikâyet etme (FR-62). */
export function ComplainDialog({ type, contentId, onSent, onGone, onClose }: Props) {
  const [reason, setReason] = useState<ComplaintReason | null>(null)
  const [description, setDescription] = useState('')
  const [errorText, setErrorText] = useState<string | null>(null)
  const failed = useRef(false)
  const { formRef, errors, busy, send, clearErrors } = useForm()

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setErrorText(null)
    void send({
      checks: { reason: reason === null ? 'Bir neden seç.' : null },
      request: () => sendComplaint(type, contentId, reason!, description.trim()),
      onSuccess: onSent,
      onError: (error) => {
        if (isNotFound(error) || hasCode(error, 'OWNER_SUSPENDED')) {
          onGone(error)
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
    <Dialog title="Şikâyet et" onClose={() => !busy && onClose(failed.current)} testId="complain-dialog">
      <p className="dialog-note">Neden şikâyet ediyorsun?</p>
      <form ref={formRef} className="dialog-form" onSubmit={submit} noValidate>
        <OptionRows
          name="reason"
          label="Neden şikâyet ediyorsun?"
          options={reasons}
          value={reason}
          onChange={(value) => {
            setReason(value)
            clearErrors('reason')
          }}
          error={errors.reason}
        />
        <TextAreaField
          name="description"
          label="Açıklama (isteğe bağlı)"
          placeholder="Yazmak istersen…"
          maxLength={MAX_DESCRIPTION}
          value={description}
          onChange={(value) => {
            setDescription(value)
            clearErrors('description')
          }}
          error={errors.description}
        />
        <DialogError text={errorText} />
        <Button type="submit" busy={busy} data-testid="submit">
          Şikâyet et
        </Button>
      </form>
    </Dialog>
  )
}
