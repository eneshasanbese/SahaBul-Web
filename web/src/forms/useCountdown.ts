import { useCallback, useEffect, useState } from 'react'

/**
 * Geri sayım. Bitiş zamanını tutar; sekme arkada kalsa da kalan süre doğrudur.
 * Bitişi baştan belliyse `firstEnd` ile verilir, değilse `start` ile başlatılır.
 */
export function useCountdown(firstEnd = 0) {
  const [end, setEnd] = useState(firstEnd)
  const [now, setNow] = useState(() => Date.now())
  const seconds = Math.max(0, Math.ceil((end - now) / 1000))
  const running = seconds > 0

  useEffect(() => {
    if (!running) return
    const timer = setInterval(() => setNow(Date.now()), 250)
    return () => clearInterval(timer)
  }, [running])

  const start = useCallback((duration: number) => {
    const started = Date.now()
    setNow(started)
    setEnd(started + duration * 1000)
  }, [])

  /** "0:45", "4:32" */
  const label = `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`
  return { seconds, label, start }
}
