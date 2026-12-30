import { useSyncExternalStore } from 'react'

/** Menünün üstte durduğu genişlik; layout.css'teki sınırla aynıdır. */
const wide = window.matchMedia('(min-width: 900px)')

function subscribe(onChange: () => void) {
  wide.addEventListener('change', onChange)
  return () => wide.removeEventListener('change', onChange)
}

export function useWideScreen(): boolean {
  return useSyncExternalStore(subscribe, () => wide.matches)
}
