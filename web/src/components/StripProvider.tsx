import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { ApiError, shortErrorText, type AppError } from '../api/errors'
import './strip.css'

const VISIBLE_MS = 4000

interface Strip {
  text: string
  onRetry?: () => void
}

interface StripActions {
  showInfo: (text: string) => void
  /**
   * İşlem hatası. Oturum düştüyse bir şey göstermez; Giriş açılır ve nedenini o yazar.
   * `text` verilmezse hatanın kendi yazısı görünür.
   */
  showError: (error: AppError, onRetry: () => void, text?: string) => void
}

const StripContext = createContext<StripActions | null>(null)

export function useStrip(): StripActions {
  const strip = useContext(StripContext)
  if (strip === null) throw new Error('StripProvider yok')
  return strip
}

/** Sayfanın altında 4 saniye duran şerit; yenisi eskisinin yerini alır. */
export function StripProvider({ children }: { children: ReactNode }) {
  const [strip, setStrip] = useState<Strip | null>(null)

  useEffect(() => {
    if (strip === null) return
    const timer = setTimeout(() => setStrip(null), VISIBLE_MS)
    return () => clearTimeout(timer)
  }, [strip])

  const showInfo = useCallback((text: string) => setStrip({ text }), [])
  const showError = useCallback((error: AppError, onRetry: () => void, text?: string) => {
    if (error instanceof ApiError && error.status === 401) return
    setStrip({ text: text ?? shortErrorText(error), onRetry })
  }, [])
  const actions = useMemo(() => ({ showInfo, showError }), [showInfo, showError])

  const retry = () => {
    setStrip(null)
    strip?.onRetry?.()
  }

  return (
    <StripContext value={actions}>
      {children}
      <div className="strip-area" role="status">
        {strip !== null && (
          <div className="strip" data-testid="strip">
            <span>{strip.text}</span>
            {strip.onRetry && (
              <button type="button" onClick={retry} data-testid="strip-retry">
                Yeniden dene
              </button>
            )}
          </div>
        )}
      </div>
    </StripContext>
  )
}
