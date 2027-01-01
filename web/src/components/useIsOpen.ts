import { useEffect, useRef } from 'react'

/** Sayfa hâlâ açık mı? Kapandıktan sonra gelen cevap için şerit gösterilmez. */
export function useIsOpen() {
  const open = useRef(false)
  useEffect(() => {
    open.current = true
    return () => {
      open.current = false
    }
  }, [])
  return open
}
