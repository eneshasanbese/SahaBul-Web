import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { api, toQueryString, type Query } from './client'
import type { AppError } from './errors'
import type { Load } from './useLoad'

const PAGE_SIZE = 20
/** Geri dönülünce açılacak listelerden kaçı saklanır. */
const REMEMBERED_LISTS = 10

interface Page<T> {
  items: T[]
  page: number
  totalItems: number
  hasNext: boolean
}

export interface PagedData<T> {
  items: T[]
  totalItems: number
  hasNext: boolean
  /** Yenilemede baştan istenecek sayfa sayısı. */
  loadedPages: number
  /** Devam için istenecek sayfa. */
  nextPage: number
  more: 'idle' | 'loading' | 'failed'
}

interface State<T> {
  /** Listenin adresi; değişince liste baştan yüklenir. */
  list: string
  load: Load<PagedData<T>>
}

/** Bırakılan listeler, tarayıcı geçmişindeki yerlerine göre. Geri tuşuyla dönünce liste aynı yerinde açılır. */
const remembered = new Map<string, { state: State<unknown>; scrollY: number }>()

/**
 * 20'şer 20'şer yüklenen liste. Adres veya sorgu değişince baştan yüklenir; geç gelen eski cevap yok sayılır.
 * Yenileme ile devamı isteme aynı anda sürmez.
 */
export function usePagedList<T extends { id: number }>(path: string, query?: Query) {
  const list = path + toQueryString(query)
  const visit = useLocation().key
  const [state, setState] = useState<State<T>>(() => {
    const saved = remembered.get(visit)?.state
    return saved?.list === list ? (saved as State<T>) : { list, load: { status: 'loading' } }
  })
  const [hidden, setHidden] = useState<ReadonlySet<number>>(new Set())
  const latest = useRef(state)
  const lastRequest = useRef(0)
  const refreshing = useRef(false)

  const update = (load: Load<PagedData<T>>) => {
    latest.current = { list, load }
    setState(latest.current)
  }
  const dataNow = () => (latest.current.load.status === 'ready' ? latest.current.load.data : null)

  /** Listeyi baştan yükler; bu sırada iskelet görünür. */
  const reload = async () => {
    const request = ++lastRequest.current
    refreshing.current = false
    update({ status: 'loading' })
    try {
      const data = await fetchPages<T>(list, 1)
      if (request === lastRequest.current) update({ status: 'ready', data })
    } catch (error) {
      if (request === lastRequest.current) update({ status: 'error', error: error as AppError })
    }
  }

  /** Ekrandaki liste dururken yeniler; yenilenemezse eski liste kalır. */
  const refresh = async () => {
    const data = dataNow()
    if (data === null || data.more === 'loading') return
    const request = ++lastRequest.current
    refreshing.current = true
    const fresh = await fetchPages<T>(list, data.loadedPages).catch(() => null)
    if (request !== lastRequest.current) return
    refreshing.current = false
    // Yenilenemeyen liste de yeniden çizilir; bu sırada sonuna gelindiyse devamı şimdi istenir
    update({ status: 'ready', data: fresh ?? { ...data } })
  }

  const loadMore = async () => {
    const data = dataNow()
    if (data === null || !data.hasNext || data.more === 'loading' || refreshing.current) return
    const request = ++lastRequest.current
    update({ status: 'ready', data: { ...data, more: 'loading' } })
    try {
      const next = append(data, await fetchPage<T>(list, data.nextPage))
      if (request === lastRequest.current) update({ status: 'ready', data: next })
    } catch {
      if (request === lastRequest.current) update({ status: 'ready', data: { ...data, more: 'failed' } })
    }
  }

  /** Kaydı listeden çıkarır, sonra listeyi arkada yeniler. */
  const remove = (id: number) => {
    const data = dataNow()
    if (data === null || !data.items.some((item) => item.id === id)) return
    const items = data.items.filter((item) => item.id !== id)
    // Süren istek eski listeyi geri getirmesin
    lastRequest.current++
    refreshing.current = false
    if (items.length === 0 && data.hasNext) {
      void reload()
      return
    }
    // Backend'deki sayfalar, çıkan kayıt kadar başa kaydı
    const nextPage = Math.floor(items.length / PAGE_SIZE)
    update({ status: 'ready', data: { ...data, items, totalItems: data.totalItems - 1, nextPage, more: 'idle' } })
    void refresh()
  }

  /** Silme isteği sürerken kayıt görünmez; yenilenen listede olsa da gizli kalır. */
  const hide = (id: number) => setHidden((ids) => new Set(ids).add(id))
  const unhide = (id: number) => setHidden((ids) => new Set([...ids].filter((other) => other !== id)))

  useEffect(() => {
    if (latest.current.list === list && latest.current.load.status === 'ready') {
      void refresh()
    } else {
      if (latest.current.list !== list) window.scrollTo(0, 0)
      void reload()
    }
    return () => {
      lastRequest.current++
    }
    // Yalnız listenin adresi değişince yeniden yüklenir
  }, [list])

  const visitNow = useRef(visit)
  visitNow.current = visit
  useLayoutEffect(() => {
    const saved = remembered.get(visit)
    if (saved?.state === latest.current) window.scrollTo(0, saved.scrollY)
    return () => {
      const data = dataNow()
      if (data === null) return
      const load = { status: 'ready' as const, data: data.more === 'loading' ? { ...data, more: 'idle' as const } : data }
      remembered.delete(visitNow.current)
      remembered.set(visitNow.current, { state: { list: latest.current.list, load }, scrollY: window.scrollY })
      if (remembered.size > REMEMBERED_LISTS) remembered.delete(remembered.keys().next().value!)
    }
  }, [])

  const load: Load<PagedData<T>> = state.list === list ? withoutHidden(state.load, hidden) : { status: 'loading' }
  return { load, reload, refresh, loadMore, remove, hide, unhide }
}

export type PagedListState<T extends { id: number }> = ReturnType<typeof usePagedList<T>>

function withoutHidden<T extends { id: number }>(
  load: Load<PagedData<T>>,
  hidden: ReadonlySet<number>,
): Load<PagedData<T>> {
  if (load.status !== 'ready' || hidden.size === 0) return load
  const items = load.data.items.filter((item) => !hidden.has(item.id))
  if (items.length === 0 && load.data.hasNext) return { status: 'loading' }
  const totalItems = load.data.totalItems - (load.data.items.length - items.length)
  return { status: 'ready', data: { ...load.data, items, totalItems } }
}

function fetchPage<T>(list: string, page: number): Promise<Page<T>> {
  return api.get<Page<T>>(`${list}${list.includes('?') ? '&' : '?'}page=${page}&size=${PAGE_SIZE}`)
}

async function fetchPages<T extends { id: number }>(list: string, count: number): Promise<PagedData<T>> {
  let data = append(null, await fetchPage<T>(list, 0))
  while (data.hasNext && data.loadedPages < count) {
    data = append(data, await fetchPage<T>(list, data.nextPage))
  }
  return data
}

/** Liste bu arada değiştiyse aynı kayıt iki sayfada gelebilir; ikincisi eklenmez. */
function append<T extends { id: number }>(loaded: PagedData<T> | null, page: Page<T>): PagedData<T> {
  const items = loaded?.items ?? []
  const known = new Set(items.map((item) => item.id))
  return {
    items: [...items, ...page.items.filter((item) => !known.has(item.id))],
    totalItems: page.totalItems,
    hasNext: page.hasNext,
    loadedPages: page.page + 1,
    nextPage: page.page + 1,
    more: 'idle',
  }
}
