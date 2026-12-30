import { useCallback, useEffect, useState } from 'react'
import type { AppError } from './errors'

export type Load<T> =
  | { status: 'loading' }
  | { status: 'error'; error: AppError }
  | { status: 'ready'; data: T }

/**
 * Sayfanın verisini yükler. `key` değişince (ör. adresteki kimlik) yeniden yüklenir; eski isteğin geç gelen
 * cevabı yok sayılır.
 */
export function useLoad<T>(key: string, request: () => Promise<T>) {
  const [attempt, setAttempt] = useState(0)
  const [result, setResult] = useState<{ id: string; load: Load<T> } | null>(null)
  const id = `${attempt} ${key}`

  useEffect(() => {
    let current = true
    const finish = (load: Load<T>) => {
      if (current) setResult({ id, load })
    }
    request().then(
      (data) => finish({ status: 'ready', data }),
      (error: AppError) => finish({ status: 'error', error }),
    )
    return () => {
      current = false
    }
    // request her çizimde yeniden oluşur; ne zaman yükleneceğini yalnız id belirler
  }, [id])

  const reload = useCallback(() => setAttempt((count) => count + 1), [])
  const load: Load<T> = result?.id === id ? result.load : { status: 'loading' }
  return { load, reload }
}
