import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { api, toQueryString, type Query } from './client'
import { hasCode, isNotFound, type AppError } from './errors'
import type { Load } from './useLoad'

const PAGE_SIZE = 20
/** Geri dönülünce açılacak listelerden kaçı saklanır. */
const REMEMBERED_LISTS = 10

/** Backend'in `PageResponse` cevabı. */
export interface Page<T> {
  items: T[]
  page: number
  totalItems: number
  hasNext: boolean
}

export interface PagedData<T, A = unknown> {
  items: T[]
  /** Son cevabın tamamı; listenin yanındaki bilgiler (ör. ortalama puan) buradan okunur. */
  answer: A
  totalItems: number
  hasNext: boolean
  /** Yenilemede baştan istenecek sayfa sayısı. */
  loadedPages: number
  /** Devam için istenecek sayfa. */
  nextPage: number
  more: 'idle' | 'loading' | 'failed'
}

interface State<T, A> {
  /** Listenin adresi; değişince liste baştan yüklenir. */
  list: string
  load: Load<PagedData<T, A>>
}

/** Bırakılan listeler, tarayıcı geçmişindeki yerlerine göre. Geri tuşuyla dönünce liste aynı yerinde açılır. */
const remembered = new Map<string, { state: State<unknown, unknown>; scrollY: number }>()

/**
 * 20'şer 20'şer yüklenen liste. Adres veya sorgu değişince baştan yüklenir; geç gelen eski cevap yok sayılır.
 * Yenileme ile devamı isteme aynı anda sürmez. `pageOf`, sayfa cevabın içinde bir alansa onu verir.
 */
export function usePagedList<T extends { id: number }, A = Page<T>>(
  path: string,
  query?: Query,
  pageOf: (answer: A) => Page<T> = (answer) => answer as unknown as Page<T>,
) {
  const list = path + toQueryString(query)
  const visit = useLocation().key
  const [state, setState] = useState<State<T, A>>(() => {
    const saved = remembered.get(visit)?.state
    return saved?.list === list ? (saved as State<T, A>) : { list, load: { status: 'loading' } }
  })
  const [hidden, setHidden] = useState<ReadonlySet<number>>(new Set())
  const latest = useRef(state)
  const lastRequest = useRef(0)
  const refreshing = useRef(false)

  const update = (load: Load<PagedData<T, A>>) => {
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
      const data = await fetchPages(list, 1, pageOf)
      if (request === lastRequest.current) update({ status: 'ready', data })
    } catch (error) {
      if (request === lastRequest.current) update({ status: 'error', error: error as AppError })
    }
  }

  /** Ekrandaki liste dururken yeniler; yenilenemezse eski liste kalır. Liste artık kişiye kapalıysa yerine hata gelir. */
  const refresh = async () => {
    const data = dataNow()
    if (data === null || data.more === 'loading') return
    const request = ++lastRequest.current
    refreshing.current = true
    let closed: AppError | null = null
    const fresh = await fetchPages(list, data.loadedPages, pageOf).catch((error: AppError) => {
      if (isNotFound(error) || hasCode(error, 'OWNER_SUSPENDED')) closed = error
      return null
    })
    if (request !== lastRequest.current) return
    refreshing.current = false
    if (closed !== null) {
      update({ status: 'error', error: closed })
      return
    }
    // Yenilenemeyen liste de yeniden çizilir; bu sırada sonuna gelindiyse devamı şimdi istenir
    update({ status: 'ready', data: fresh ?? { ...data } })
  }

  const loadMore = async () => {
    const data = dataNow()
    if (data === null || !data.hasNext || data.more === 'loading' || refreshing.current) return
    const request = ++lastRequest.current
    update({ status: 'ready', data: { ...data, more: 'loading' } })
    try {
      const next = append(data, await fetchPage<A>(list, data.nextPage), pageOf)
      if (request === lastRequest.current) update({ status: 'ready', data: next })
    } catch {
      if (request === lastRequest.current) update({ status: 'ready', data: { ...data, more: 'failed' } })
    }
  }

  /** Aynı kimlikli kaydın yerine yenisini koyar; liste yeniden istenmez. */
  const replace = (item: T) => {
    const data = dataNow()
    if (data === null || !data.items.some(({ id }) => id === item.id)) return
    // Süren istek kaydın eski hâlini geri getirmesin
    lastRequest.current++
    refreshing.current = false
    const items = data.items.map((old) => (old.id === item.id ? item : old))
    update({ status: 'ready', data: { ...data, items, more: 'idle' } })
  }

  /** Kayıtları listeden çıkarır, sonra listeyi arkada yeniler. */
  const remove = (...ids: number[]) => {
    const data = dataNow()
    if (data === null) return
    const items = data.items.filter((item) => !ids.includes(item.id))
    if (items.length === data.items.length) return
    // Süren istek eski listeyi geri getirmesin
    lastRequest.current++
    refreshing.current = false
    if (items.length === 0 && data.hasNext) {
      void reload()
      return
    }
    // Backend'deki sayfalar, çıkan kayıtlar kadar başa kaydı
    const nextPage = Math.floor(items.length / PAGE_SIZE)
    update({ status: 'ready', data: { ...data, items, totalItems: data.totalItems - (data.items.length - items.length), nextPage, more: 'idle' } })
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

  const load: Load<PagedData<T, A>> = state.list === list ? withoutHidden(state.load, hidden) : { status: 'loading' }
  return { load, reload, refresh, loadMore, replace, remove, hide, unhide, dataNow }
}

/** Listeyi çizen parçanın kullandıkları. */
export interface PagedListState<T> {
  load: Load<PagedData<T>>
  reload: () => Promise<void>
  loadMore: () => Promise<void>
}

function withoutHidden<T extends { id: number }, A>(
  load: Load<PagedData<T, A>>,
  hidden: ReadonlySet<number>,
): Load<PagedData<T, A>> {
  if (load.status !== 'ready' || hidden.size === 0) return load
  const items = load.data.items.filter((item) => !hidden.has(item.id))
  if (items.length === 0 && load.data.hasNext) return { status: 'loading' }
  const totalItems = load.data.totalItems - (load.data.items.length - items.length)
  return { status: 'ready', data: { ...load.data, items, totalItems } }
}

function fetchPage<A>(list: string, page: number): Promise<A> {
  return api.get<A>(`${list}${list.includes('?') ? '&' : '?'}page=${page}&size=${PAGE_SIZE}`)
}

async function fetchPages<T extends { id: number }, A>(
  list: string,
  count: number,
  pageOf: (answer: A) => Page<T>,
): Promise<PagedData<T, A>> {
  let data = append(null, await fetchPage<A>(list, 0), pageOf)
  while (data.hasNext && data.loadedPages < count) {
    data = append(data, await fetchPage<A>(list, data.nextPage), pageOf)
  }
  return data
}

/** Liste bu arada değiştiyse aynı kayıt iki sayfada gelebilir; ikincisi eklenmez. */
function append<T extends { id: number }, A>(
  loaded: PagedData<T, A> | null,
  answer: A,
  pageOf: (answer: A) => Page<T>,
): PagedData<T, A> {
  const page = pageOf(answer)
  const items = loaded?.items ?? []
  const known = new Set(items.map((item) => item.id))
  return {
    items: [...items, ...page.items.filter((item) => !known.has(item.id))],
    answer,
    totalItems: page.totalItems,
    hasNext: page.hasNext,
    loadedPages: page.page + 1,
    nextPage: page.page + 1,
    more: 'idle',
  }
}
