import { useState, type ReactNode } from 'react'
import { ApiError, shortErrorText, type AppError } from '../api/errors'
import { Button } from './Button'
import { Dialog } from './Dialog'

interface Props {
  title: string
  text: ReactNode
  /** Açıklamanın altındaki bilgi kutusu. */
  info?: ReactNode
  confirmLabel: string
  cancelLabel: string
  /** Backend'in hata kodu → pencerede yazacak metin. Burada olmayan hata genel yazısıyla görünür. */
  errorTexts?: Record<string, string>
  /** Hata fırlatırsa pencere açık kalır ve hatayı gösterir. Başarılı olunca pencereyi sayfa kaldırır. */
  onConfirm: () => Promise<void>
  onCancel: () => void
}

/** Geri alınamayan bir işlemden önce sorulan soru. İstek sürerken kapanmaz. */
export function ConfirmDialog(props: Props) {
  const { title, text, info, confirmLabel, cancelLabel, errorTexts = {}, onConfirm, onCancel } = props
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

  const knownText = error instanceof ApiError ? errorTexts[error.code] : undefined

  return (
    <Dialog title={title} onClose={cancel} testId="confirm-dialog">
      <p>{text}</p>
      {info !== undefined && <div className="info-box confirm-info">{info}</div>}
      <div className="confirm-actions">
        {error !== null && (
          <p className="field-error" role="alert" data-testid="confirm-error">
            {knownText ?? `${shortErrorText(error)} Yeniden dene.`}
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
