import { useEffect, useRef, useState, type ReactNode } from 'react'
import { ApiError } from '../api/errors'
import { ConfirmDialog } from './ConfirmDialog'
import { TextAreaField } from './fields'

const MAX_REASON = 500

interface Props {
  title: string
  text: ReactNode
  /** Boş alandaki ipucu. */
  placeholder: string
  info: string
  confirmLabel: string
  errorTexts?: Record<string, string>
  /** Hata fırlatırsa pencere açık kalır; gerekçenin hatası alanın altında, diğerleri düğmenin üstünde yazar. */
  onConfirm: (reason: string) => Promise<void>
  onCancel: () => void
}

/** Gerekçe yazmanın zorunlu olduğu onay penceresi. */
export function ReasonDialog({ placeholder, onConfirm, ...rest }: Props) {
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string>()
  const field = useRef<HTMLTextAreaElement>(null)

  useEffect(() => field.current?.focus(), [])

  const showError = (text: string) => {
    setError(text)
    field.current?.focus()
  }

  const confirm = async () => {
    if (reason.trim() === '') return showError('Gerekçeyi yaz.')
    try {
      await onConfirm(reason.trim())
    } catch (failure) {
      const text = failure instanceof ApiError ? failure.fieldErrors.reason : undefined
      if (text === undefined) throw failure
      showError(text)
    }
  }

  return (
    <ConfirmDialog {...rest} cancelLabel="Vazgeç" onConfirm={confirm}>
      <div className="confirm-field">
        <TextAreaField
          ref={field}
          name="reason"
          label="Gerekçe"
          placeholder={placeholder}
          maxLength={MAX_REASON}
          value={reason}
          onChange={(text) => {
            setReason(text)
            setError(undefined)
          }}
          error={error}
        />
      </div>
    </ConfirmDialog>
  )
}
