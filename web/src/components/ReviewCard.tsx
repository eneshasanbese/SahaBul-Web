import { Star } from 'lucide-react'
import type { PitchReview } from '../api/pitches'
import { countText, dateText, ratingText } from '../format/formats'
import { turkeyDay } from '../format/hourOptions'
import './review-card.css'

/** Yorum ve altında cevapları, eskiden yeniye. */
export function ReviewCard({ review, today }: { review: PitchReview; today: string }) {
  return (
    <article className="card review-card" data-testid={`review-${review.id}`}>
      <p className="review-author">
        <strong>{review.authorName}</strong>
        <time dateTime={review.createdAt}>{dateText(turkeyDay(review.createdAt), today)}</time>
      </p>
      <Stars count={review.rating} size={14} />
      <p className="review-text">{review.comment}</p>
      {review.replies.length > 0 && (
        <ul className="review-replies">
          {review.replies.map((reply) => (
            <li key={reply.id} data-testid={`reply-${reply.id}`}>
              <p className="review-author review-author-small">
                <strong>{reply.authorName}</strong>
                {reply.businessReply && <span className="review-business">İşletme</span>}
                <time dateTime={reply.createdAt}>{dateText(turkeyDay(reply.createdAt), today)}</time>
              </p>
              <p className="review-reply-text">{reply.text}</p>
            </li>
          ))}
        </ul>
      )}
    </article>
  )
}

/** Büyük ortalama, yıldızlar ve yorum sayısı. */
export function RatingSummary({ average, count }: { average: number; count: number }) {
  return (
    <div className="card rating-summary" data-testid="rating-summary">
      <strong>{ratingText(average)}</strong>
      <div>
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
