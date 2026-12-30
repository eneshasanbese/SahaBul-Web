import { useEffect, useRef, type ReactNode } from 'react'
import type { PagedListState } from '../api/usePagedList'
import { ErrorView } from './ErrorView'
import { Spinner } from './Spinner'
import './paged-list.css'

interface Props<T extends { id: number }> {
  list: PagedListState<T>
  /** İlk sayfa gelene kadar görünen iskeletler. */
  skeleton: ReactNode
  empty: ReactNode
  children: (item: T) => ReactNode
}

/** Kartların listesi: yükleniyor, hata ve boş durumları; sonuna gelince devamı yüklenir. */
export function PagedList<T extends { id: number }>({ list, skeleton, empty, children }: Props<T>) {
  const { load, reload, loadMore } = list
  if (load.status === 'loading') {
    return (
      <div className="paged-list" role="status" aria-label="Yükleniyor" data-testid="list-loading">
        {skeleton}
      </div>
    )
  }
  if (load.status === 'error') return <ErrorView error={load.error} onRetry={() => void reload()} />
  const { items, hasNext, more } = load.data
  if (items.length === 0) return empty
  return (
    <>
      <ul className="paged-list" data-testid="list">
        {items.map((item) => (
          <li key={item.id}>{children(item)}</li>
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
