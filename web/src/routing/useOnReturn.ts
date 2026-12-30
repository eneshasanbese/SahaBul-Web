import { useEffect, useRef } from 'react'

/** Kişi başka sekmeden veya uygulamadan bu sayfaya dönünce çağrılır. */
export function useOnReturn(onReturn: () => void) {
  const latest = useRef(onReturn)
  latest.current = onReturn
  useEffect(() => {
    const onChange = () => {
      if (document.visibilityState === 'visible') latest.current()
    }
    document.addEventListener('visibilitychange', onChange)
    return () => document.removeEventListener('visibilitychange', onChange)
  }, [])
}
