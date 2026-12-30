import { ChevronLeft, ChevronRight, Image } from 'lucide-react'
import { useRef, useState, type ReactNode } from 'react'
import { photoUrl } from '../api/pitches'
import './photo-view.css'

interface Props {
  photoIds: number[]
  /** Fotoğrafların üstünde duran düğmeler. */
  children?: ReactNode
}

/** Yana kaydırılan fotoğraflar. Fareyle ok düğmeleri, dokunmatik ekranda parmak kullanılır. */
export function PhotoView({ photoIds, children }: Props) {
  const [shown, setShown] = useState(0)
  const list = useRef<HTMLUListElement>(null)

  const show = (index: number) => {
    const { clientWidth } = list.current!
    list.current!.scrollTo({ left: index * clientWidth, behavior: 'smooth' })
  }

  return (
    <section className="photo-view" aria-label="Fotoğraflar" data-testid="photos">
      {photoIds.length === 0 ? (
        <Image size={34} className="photo-view-empty" aria-hidden />
      ) : (
        <ul
          ref={list}
          className="photo-view-list"
          onScroll={({ currentTarget }) =>
            setShown(Math.round(currentTarget.scrollLeft / Math.max(currentTarget.clientWidth, 1)))
          }
        >
          {photoIds.map((id, index) => (
            <li key={id}>
              <Photo id={id} number={index + 1} />
            </li>
          ))}
        </ul>
      )}
      {shown > 0 && (
        <button
          type="button"
          className="round-button photo-view-previous"
          onClick={() => show(shown - 1)}
          aria-label="Önceki fotoğraf"
          data-testid="previous-photo"
        >
          <ChevronLeft size={20} aria-hidden />
        </button>
      )}
      {shown < photoIds.length - 1 && (
        <button
          type="button"
          className="round-button photo-view-next"
          onClick={() => show(shown + 1)}
          aria-label="Sonraki fotoğraf"
          data-testid="next-photo"
        >
          <ChevronRight size={20} aria-hidden />
        </button>
      )}
      {photoIds.length > 0 && (
        <div className="photo-view-dots" aria-hidden>
          {photoIds.map((id, index) => (
            <span key={id} className={index === shown ? 'photo-view-dot-shown' : undefined} />
          ))}
        </div>
      )}
      {children}
    </section>
  )
}

function Photo({ id, number }: { id: number; number: number }) {
  const [failed, setFailed] = useState(false)
  if (failed) return <Image size={34} className="photo-view-empty" aria-label={`Fotoğraf ${number} yüklenemedi`} />
  return <img src={photoUrl(id)} alt={`Fotoğraf ${number}`} onError={() => setFailed(true)} />
}
