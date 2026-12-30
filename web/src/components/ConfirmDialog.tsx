import { useState } from 'react'
import { shortErrorText, type AppError } from '../api/errors'
import { Button } from './Button'
import { Dialog } from './Dialog'

interface Props {
  title: string
  text: string
  confirmLabel: string
  cancelLabel: string
  /** Hata fırlatırsa pencere açık kalır ve hatayı gösterir. Başarılı olunca pencereyi sayfa kaldırır. */
  onConfirm: () => Promise<void>
  onCancel: () => void
}

/** Geri alınamayan bir işlemden önce sorulan soru. İstek sürerken kapanmaz. */
export function ConfirmDialog({ title, text, confirmLabel, cancelLabel, onConfirm, onCancel }: Props) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<AppError | null>(null)

  const confirm = async () => {
    setBusy(true)
    setError(null)
    try {
      await onConfirm()
    } catch (failure) {
      setError(failure as AppError)
    } finally {
      setBusy(false)
    }
  }

  const cancel = () => {
    if (!busy) onCancel()
  }

  return (
    <Dialog title={title} onClose={cancel} testId="confirm-dialog">
      <p>{text}</p>
      <div className="confirm-actions">
        {error !== null && (
          <p className="field-error" role="alert" data-testid="confirm-error">
            {shortErrorText(error)} Yeniden dene.
          </p>
        )}
        <Button variant="danger" busy={busy} onClick={() => void confirm()} data-testid="confirm">
          {confirmLabel}
        </Button>
        <button type="button" className="link-button" disabled={busy} onClick={cancel} data-testid="cancel">
          {cancelLabel}
        </button>
      </div>
    </Dialog>
  )
}
