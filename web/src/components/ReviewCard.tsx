import { Reply, Star } from 'lucide-react'
import type { PitchReview, ReviewReply } from '../api/pitches'
import { countText, dateText, ratingText } from '../format/formats'
import { turkeyDay } from '../format/hourOptions'
import { ComplaintFlag } from './ComplaintFlag'
import './review-card.css'

interface Props {
  review: PitchReview
  today: string
  /** Verilirse altında "Cevap yaz" durur. */
  onReply?: () => void
  /** Verilirse şikâyet bayrakları görünür; yorumun kendisi için `null` ile çağrılır. */
  onComplain?: (reply: ReviewReply | null) => void
}

/** Yorum ve altında cevapları, eskiden yeniye. */
export function ReviewCard({ review, today, onReply, onComplain }: Props) {
  return (
    <article className="card review-card" data-testid={`review-${review.id}`}>
      <div className="review-head">
        <p className="review-author">
          <strong>{review.authorName}</strong>
          <time dateTime={review.createdAt}>{dateText(turkeyDay(review.createdAt), today)}</time>
        </p>
        {onComplain && (
          <ComplaintFlag
            content={review}
            label="Yorumu şikâyet et"
            name={`review-${review.id}`}
            onClick={() => onComplain(null)}
          />
        )}
      </div>
      <Stars count={review.rating} size={14} />
      <p className="review-text">{review.comment}</p>
      {review.replies.length > 0 && (
        <ul className="review-replies">
          {review.replies.map((reply) => (
            <li key={reply.id} data-testid={`reply-${reply.id}`}>
              <ReplyText reply={reply} today={today} onComplain={onComplain && (() => onComplain(reply))} />
            </li>
          ))}
        </ul>
      )}
      {onReply && (
        <button
          type="button"
          className="link-button review-reply-button"
          onClick={onReply}
          data-testid={`write-reply-${review.id}`}
        >
          <Reply size={16} aria-hidden />
          Cevap yaz
        </button>
      )}
    </article>
  )
}

/** Yoruma yazılan cevap. */
export function ReplyText({ reply, today, onComplain }: { reply: ReviewReply; today: string; onComplain?: () => void }) {
  return (
    <>
      <div className="review-head">
        <p className="review-author review-author-small">
          <strong>{reply.authorName}</strong>
          {reply.businessReply && <span className="review-business">İşletme</span>}
          <time dateTime={reply.createdAt}>{dateText(turkeyDay(reply.createdAt), today)}</time>
        </p>
        {onComplain && (
          <ComplaintFlag content={reply} label="Cevabı şikâyet et" name={`reply-${reply.id}`} onClick={onComplain} />
        )}
      </div>
      <p className="review-reply-text">{reply.text}</p>
    </>
  )
}

/** Büyük ortalama, yıldızlar ve yorum sayısı; `title` verilirse üstünde sahanın adı durur. */
export function RatingSummary({ average, count, title }: { average: number; count: number; title?: string }) {
  return (
    <div className="card rating-summary" data-testid="rating-summary">
      <strong>{ratingText(average)}</strong>
      <div>
        {title !== undefined && <h2>{title}</h2>}
        {/* Dolu yıldız sayısı ortalamanın tam kısmıdır: "4,6" → 4 */}
        <Stars count={Math.floor(average)} size={16} />
        <span>{countText(count)} yorum</span>
      </div>
    </div>
  )
}

export function Stars({ count, size }: { count: number; size: number }) {
  return (
    <span className="stars" role="img" aria-label={`5 üzerinden ${count} yıldız`}>
      {[1, 2, 3, 4, 5].map((star) => (
        <Star key={star} size={size} fill="currentColor" className={star <= count ? 'star-filled' : undefined} />
      ))}
    </span>
  )
}
