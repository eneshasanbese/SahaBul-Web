import { useState, type ReactNode } from 'react'
import { dialogErrorText, type AppError } from '../api/errors'
import { Button } from './Button'
import { Dialog } from './Dialog'
import { DialogError } from './DialogError'

interface Props {
  title: string
  text: ReactNode
  /** Açıklamanın altındaki bilgi kutusu. */
  info?: ReactNode
  /** Açıklamayla bilgi kutusu arasındaki alan. */
  children?: ReactNode
  confirmLabel: string
  /** Geri alınabilen veya kimseye zarar vermeyen işlemde `primary`. */
  confirmVariant?: 'danger' | 'primary'
  cancelLabel: string
  /** Backend'in hata kodu → pencerede yazacak metin. Burada olmayan hata genel yazısıyla görünür. */
  errorTexts?: Record<string, string>
  /** Hata fırlatırsa pencere açık kalır ve hatayı gösterir. Başarılı olunca pencereyi sayfa kaldırır. */
  onConfirm: () => Promise<void>
  onCancel: () => void
}

/** Bir işlemden önce sorulan soru. İstek sürerken kapanmaz. */
export function ConfirmDialog(props: Props) {
  const { title, text, info, children, confirmLabel, confirmVariant = 'danger', cancelLabel, errorTexts } = props
  const { onConfirm, onCancel } = props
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
      {children}
      {info !== undefined && <div className="info-box confirm-info">{info}</div>}
      <div className="confirm-actions">
        <DialogError text={error && dialogErrorText(error, errorTexts)} />
        <Button variant={confirmVariant} busy={busy} onClick={() => void confirm()} data-testid="confirm">
          {confirmLabel}
        </Button>
        <button type="button" className="link-button" disabled={busy} onClick={cancel} data-testid="cancel">
          {cancelLabel}
        </button>
      </div>
    </Dialog>
  )
}
