import { useEffect, useRef, useState } from 'react'

const TYPING_DELAY_MS = 400

/**
 * Arama alanının metni. Yazma bitince `onSearch` çağrılır; o da `take` ile metni alıp uygular. `search`, şu an
 * uygulanmış olan aramadır; adres dışarıdan değişirse (ör. menüden aynı sayfaya basıldı) alana o yazılır.
 */
export function useSearchText(search: string, onSearch: () => void) {
  const [text, setText] = useState(search)
  const applied = useRef(search)

  // Zamanlayıcı, yazmaya başlandıktan sonra değişen filtreyi de görsün
  const latest = useRef(onSearch)
  latest.current = onSearch

  useEffect(() => {
    if (text.trim() === applied.current) return
    const timer = setTimeout(() => {
      // Bu sırada filtre uygulandıysa metin onunla birlikte gitti
      if (text.trim() !== applied.current) latest.current()
    }, TYPING_DELAY_MS)
    return () => clearTimeout(timer)
  }, [text])

  useEffect(() => {
    if (search === applied.current) return
    applied.current = search
    setText(search)
  }, [search])

  /** Alandaki metni uygulanmış sayar ve döndürür. */
  const take = () => {
    applied.current = text.trim()
    return applied.current
  }

  return { text, setText, take }
}
