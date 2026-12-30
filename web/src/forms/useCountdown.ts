import { useCallback, useEffect, useState } from 'react'

/** Geri sayım. Bitiş zamanını tutar; sekme arkada kalsa da kalan süre doğrudur. */
export function useCountdown() {
  const [end, setEnd] = useState(0)
  const [now, setNow] = useState(0)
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
