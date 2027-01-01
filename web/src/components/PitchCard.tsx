import { Heart, Image, Star } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router'
import type { MyPitchCard } from '../api/myPitches'
import { thumbnailUrl, type PitchCardData } from '../api/pitches'
import { countText, pitchTypeText, playersText, ratingText } from '../format/formats'
import { PitchStatusTag } from './PitchStatusTag'
import './pitch-card.css'

interface Props {
  pitch: PitchCardData
  price: string | null
  to: string
  /** Verilirse kartta dolu kalp görünür. */
  onRemoveFavorite?: () => void
}

/** Saha kartı. Yayında olmayan favori soluk görünür ve açılmaz; kalbi çalışır. */
export function PitchCard({ pitch, price, to, onRemoveFavorite }: Props) {
  return (
    <article className={pitch.visible ? 'pitch-card' : 'pitch-card pitch-card-hidden'} data-testid={`pitch-${pitch.id}`}>
      <PitchPhoto photoId={pitch.coverPhotoId} />
      <div className="pitch-card-text">
        <h2 className={onRemoveFavorite && 'pitch-card-name-short'}>
          {pitch.visible ? (
            <Link to={to} className="pitch-card-link">
              {pitch.businessName}
            </Link>
          ) : (
            pitch.businessName
          )}
        </h2>
        <p className="pitch-card-muted">
          {pitch.name} · {pitch.districtName}
        </p>
        {pitch.visible ? (
          <RatingLine average={pitch.averageRating} count={pitch.reviewCount} />
        ) : (
          <p className="pitch-card-muted">Şu an yayında değil</p>
        )}
        {price !== null && <p className="pitch-card-price">{price}</p>}
      </div>
      {onRemoveFavorite && (
        <button
          type="button"
          className="pitch-card-heart"
          onClick={onRemoveFavorite}
          aria-label="Favorilerden çıkar"
          data-testid={`remove-favorite-${pitch.id}`}
        >
          <Heart size={20} fill="currentColor" aria-hidden />
        </button>
      )}
    </article>
  )
}

/** İşletmenin kendi sahasının kartı. */
export function BusinessPitchCard({ pitch, to }: { pitch: MyPitchCard; to: string }) {
  return (
    <article className="pitch-card" data-testid={`pitch-${pitch.id}`}>
      <PitchPhoto photoId={pitch.coverPhotoId} />
      <div className="pitch-card-text">
        <h2>
          <Link to={to} className="pitch-card-link">
            {pitch.name}
          </Link>
        </h2>
        <p className="pitch-card-muted">
          {pitchTypeText(pitch.covered)} · {playersText(pitch.playersPerSide)}
        </p>
        <RatingLine average={pitch.averageRating} count={pitch.reviewCount} />
        <div className="pitch-card-status">
          <PitchStatusTag status={pitch.status} />
        </div>
      </div>
    </article>
  )
}

/** Fotoğraf yoksa veya yüklenemezse yerinde resim simgesi durur. */
function PitchPhoto({ photoId }: { photoId: number | null }) {
  const [failedId, setFailedId] = useState<number | null>(null)
  return (
    <div className="pitch-card-photo">
      {photoId === null || photoId === failedId ? (
        <Image size={34} aria-hidden />
      ) : (
        <img src={thumbnailUrl(photoId)} alt="" loading="lazy" onError={() => setFailedId(photoId)} />
      )}
    </div>
  )
}

export function RatingLine({ average, count }: { average: number | null; count: number }) {
  if (average === null) return <p className="rating-line">Henüz puan yok</p>
  return (
    <p className="rating-line">
      <Star size={14} fill="currentColor" className="rating-line-star" aria-hidden />
      <strong>{ratingText(average)}</strong>
      <span>({countText(count)} yorum)</span>
    </p>
  )
}
