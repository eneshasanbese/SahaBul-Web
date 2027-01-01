import { useEffect, useRef, type ReactNode } from 'react'
import type { AppError } from '../api/errors'
import type { PagedListState } from '../api/usePagedList'
import { ErrorView } from './ErrorView'
import { Spinner } from './Spinner'
import './paged-list.css'

interface Props<T extends { id: number }> {
  list: PagedListState<T>
  /** İlk sayfa gelene kadar görünen iskeletler. */
  skeleton: ReactNode
  empty: ReactNode
  /** Listenin yerinde duran hata; verilmezse genel hata görünümü. */
  errorView?: (error: AppError, retry: () => void) => ReactNode
  /** `previous`, listede bir öncekidir; araya başlık koymak için. */
  children: (item: T, previous: T | undefined) => ReactNode
}

/** Kartların listesi: yükleniyor, hata ve boş durumları; sonuna gelince devamı yüklenir. */
export function PagedList<T extends { id: number }>({ list, skeleton, empty, errorView, children }: Props<T>) {
  const { load, reload, loadMore } = list
  if (load.status === 'loading') {
    return (
      <div className="paged-list" role="status" aria-label="Yükleniyor" data-testid="list-loading">
        {skeleton}
      </div>
    )
  }
  if (load.status === 'error') {
    const retry = () => void reload()
    return errorView?.(load.error, retry) ?? <ErrorView error={load.error} onRetry={retry} />
  }
  const { items, hasNext, more } = load.data
  if (items.length === 0) return empty
  return (
    <>
      <ul className="paged-list" data-testid="list">
        {items.map((item, index) => (
          <li key={item.id}>{children(item, items[index - 1])}</li>
        ))}
      </ul>
      {hasNext && more === 'failed' && (
        <p className="paged-list-more" data-testid="more-failed">
          Devamı yüklenemedi.
          <button type="button" className="link-button" onClick={() => void loadMore()}>
            Yeniden dene
          </button>
        </p>
      )}
      {hasNext && more !== 'failed' && <MoreMark key={items.length} data={load.data} onSeen={() => void loadMore()} />}
    </>
  )
}

/** Listenin sonundaki yükleniyor işareti; ekrana girince devamı istenir. */
function MoreMark({ data, onSeen }: { data: unknown; onSeen: () => void }) {
  const mark = useRef<HTMLDivElement>(null)
  useEffect(() => {
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) onSeen()
    })
    observer.observe(mark.current!)
    return () => observer.disconnect()
    // Liste her yenilendiğinde yeniden bakılır; işaret hâlâ ekrandaysa devamı istenir
  }, [data])
  return (
    <div ref={mark} className="paged-list-more">
      <Spinner size={22} />
    </div>
  )
}
