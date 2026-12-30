import { useEffect, useRef, useState } from 'react'
import { ApiError, type AppError } from '../api/errors'
import { useStrip } from '../components/StripProvider'

/** Alan adı → hata yazısı. Yazısı boş olan alan yalnız kırmızı kenarla görünür. */
export type FieldErrors = Record<string, string>

interface Request<T> {
  /** Alan adı → hata yazısı veya `null`. Hatalı alan varsa istek gönderilmez. */
  checks?: Record<string, string | null>
  request: () => Promise<T>
  onSuccess: (result: T) => void
  /** Koda özel alan hataları; `undefined` ise backend'in `fieldErrors`'ı yazılır. */
  fieldErrorsOf?: (error: ApiError) => FieldErrors | undefined
  /** Hatayı sayfa kendisi gösterdiyse `true` döndürür; alan hatası ve şerit çıkmaz. */
  onError?: (error: AppError) => boolean
  onFieldErrors?: (errors: FieldErrors) => void
  /** Koda özel şerit yazısı. */
  stripText?: (error: ApiError) => string | undefined
  /** Şeritteki "Yeniden dene". Verilmezse form, alanlarda o an yazan değerlerle yeniden gönderilir. */
  onRetry?: () => void
}

/** Formun gönderilmesi ve hataları. `formRef`, `<form>` öğesine verilir. */
export function useForm() {
  const formRef = useRef<HTMLFormElement>(null)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [busy, setBusy] = useState(false)
  const sending = useRef(false)
  const open = useRef(false)
  const focusError = useRef(false)
  const { showError } = useStrip()

  useEffect(() => {
    open.current = true
    return () => {
      open.current = false
    }
  }, [])

  useEffect(() => {
    if (!focusError.current) return
    // Hatalı alan başka adımdaysa o adım çizilene kadar beklenir
    const field = formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]')
    if (!field) return
    focusError.current = false
    field.focus()
  })

  const showFieldErrors = (fieldErrors: FieldErrors) => {
    focusError.current = true
    setErrors(fieldErrors)
  }

  /** İstek sürerken yeniden çağrılırsa bir şey yapmaz. Sayfa kapandıktan sonra gelen cevap yok sayılır. */
  const send = async <T>(options: Request<T>) => {
    if (sending.current) return
    const failed = Object.entries(options.checks ?? {}).filter((entry): entry is [string, string] => entry[1] !== null)
    if (failed.length > 0) {
      showFieldErrors(Object.fromEntries(failed))
      return
    }

    setErrors({})
    sending.current = true
    setBusy(true)
    try {
      const result = await options.request()
      if (open.current) options.onSuccess(result)
    } catch (error) {
      if (open.current) showFailure(error as AppError, options)
    } finally {
      sending.current = false
      setBusy(false)
    }
  }

  const showFailure = <T>(error: AppError, options: Request<T>) => {
    if (options.onError?.(error)) return
    if (error instanceof ApiError) {
      const fieldErrors = options.fieldErrorsOf?.(error) ?? error.fieldErrors
      if (Object.keys(fieldErrors).length > 0) {
        showFieldErrors(fieldErrors)
        options.onFieldErrors?.(fieldErrors)
        return
      }
    }
    const retry = options.onRetry ?? (() => formRef.current?.requestSubmit())
    showError(error, retry, error instanceof ApiError ? options.stripText?.(error) : undefined)
  }

  /** Alanın değeri değişince hatası kalkar. */
  const clearErrors = (...fields: string[]) =>
    setErrors((current) => Object.fromEntries(Object.entries(current).filter(([field]) => !fields.includes(field))))

  return { formRef, errors, busy, send, showFieldErrors, clearErrors }
}
