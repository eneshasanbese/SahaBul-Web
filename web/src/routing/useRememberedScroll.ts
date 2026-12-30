import { useLayoutEffect, useRef } from 'react'
import { useLocation } from 'react-router'

/** Sayfaların bırakıldığı kaydırma yeri, tarayıcı geçmişindeki yerlerine göre. */
const places = new Map<string, number>()

/** Geri dönülen sayfa bırakıldığı yerde açılır. Sayfanın verisi ilk çizimde hazır olmalıdır (`useLiveLoad`). */
export function useRememberedScroll() {
  const visit = useLocation().key
  const visitNow = useRef(visit)
  visitNow.current = visit
  useLayoutEffect(() => {
    const place = places.get(visit)
    if (place !== undefined) window.scrollTo(0, place)
    return () => {
      places.set(visitNow.current, window.scrollY)
    }
  }, [])
}
