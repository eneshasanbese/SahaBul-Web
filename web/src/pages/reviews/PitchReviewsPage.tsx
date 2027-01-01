import { MessageSquare } from 'lucide-react'
import { useState } from 'react'
import { generatePath, useParams } from 'react-router'
import { isNotFound, type AppError } from '../../api/errors'
import type { PitchReview, PitchReviews, ReviewReply } from '../../api/pitches'
import { usePagedList } from '../../api/usePagedList'
import { ComplainDialog } from '../../components/ComplainDialog'
import { PagedList } from '../../components/PagedList'
import { PageHeader } from '../../components/PageHeader'
import { HiddenPitchView, PitchErrorView } from '../../components/PitchErrorView'
import { RatingSummary, ReviewCard } from '../../components/ReviewCard'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { useIsOpen } from '../../components/useIsOpen'
import { turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useGoBack } from '../../routing/useGoBack'
import { useOnReturn } from '../../routing/useOnReturn'
import { visitorOf } from '../../routing/visitor'
import { useSession } from '../../session/SessionProvider'
import { ReplyDialog } from './ReplyDialog'
import './reviews.css'

/** Ekran 9: Saha yorumları. Girişsiz kişi de okur (FR-09). */
export function PitchReviewsPage() {
  const { pitchId = '' } = useParams()
  const id = /^[1-9]\d{0,17}$/.test(pitchId) ? Number(pitchId) : 0
  return <Reviews key={id} pitchId={id} />
}

function Reviews({ pitchId }: { pitchId: number }) {
  const visitor = visitorOf(useSession().user)
  const isStaff = visitor === 'owner' || visitor === 'employee'
  // Çalışan yorumları yalnız okur (FR-47)
  const canReply = visitor === 'player' || visitor === 'owner'
  const reviews = usePagedList<PitchReview, PitchReviews>(
    `/api/pitches/${pitchId}/reviews`,
    undefined,
    (answer) => answer.reviews,
  )
  const [replyingTo, setReplyingTo] = useState<PitchReview | null>(null)
  /** `reply` `null` ise yorumun kendisi. */
  const [complaining, setComplaining] = useState<{ reviewId: number; reply: ReviewReply | null } | null>(null)
  const { showInfo } = useStrip()
  const goBack = useGoBack(generatePath(isStaff ? paths.editPitch : paths.pitch, { pitchId: String(pitchId) }))
  useOnReturn(() => void reviews.refresh())

  const open = useIsOpen()

  const explainGone = async (text: string | null) => {
    setReplyingTo(null)
    setComplaining(null)
    await reviews.refresh()
    // Saha da yayından kalktıysa listenin yerinde zaten nedeni yazar
    if (text !== null && open.current && reviews.dataNow() !== null) showInfo(text)
  }

  /** Yalnız o içeriğin bayrağını doldurur. Pencere açıkken yenilenmiş olabilecek liste kullanılır. */
  const fillFlag = (reviewId: number, reply: ReviewReply | null) => {
    setComplaining(null)
    const review = reviews.dataNow()?.items.find((item) => item.id === reviewId)
    if (review === undefined) return
    const filled = { complainable: false, complained: true }
    reviews.replace(
      reply === null
        ? { ...review, ...filled }
        : { ...review, replies: review.replies.map((old) => (old.id === reply.id ? { ...old, ...filled } : old)) },
    )
  }

  const { load } = reviews
  const today = turkeyToday()
  return (
    <div className="reviews-page">
      <PageHeader title="Yorumlar" onBack={goBack} />
      {load.status === 'ready' && load.data.answer.averageRating !== null && (
        <RatingSummary
          title={`${load.data.answer.businessName} · ${load.data.answer.pitchName}`}
          average={load.data.answer.averageRating}
          count={load.data.answer.reviewCount}
        />
      )}
      <PagedList
        list={reviews}
        skeleton={Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} height={110} />
        ))}
        empty={
          <StatusView
            testId="empty"
            icon={MessageSquare}
            title="Henüz yorum yok"
            text="Bu sahada oynayanlar maçtan sonra puan ve yorum yazabilir."
          />
        }
        errorView={(error, retry) =>
          !isStaff && isNotFound(error) ? <HiddenPitchView /> : <PitchErrorView error={error} onRetry={retry} />
        }
      >
        {(review) => (
          <ReviewCard
            review={review}
            today={today}
            onReply={canReply ? () => setReplyingTo(review) : undefined}
            onComplain={(reply) => setComplaining({ reviewId: review.id, reply })}
          />
        )}
      </PagedList>
      {replyingTo !== null && (
        <ReplyDialog
          review={replyingTo}
          asBusiness={visitor === 'owner'}
          onSent={(review) => {
            setReplyingTo(null)
            reviews.replace(review)
          }}
          onGone={() => void explainGone('Yorum kaldırıldığı için cevap yazılamaz.')}
          onClose={(failed) => {
            setReplyingTo(null)
            // Bağlantı koptuğunda cevap kaydedilmiş olabilir
            if (failed) void reviews.refresh()
          }}
        />
      )}
      {complaining !== null && (
        <ComplainDialog
          type={complaining.reply === null ? 'REVIEW' : 'REPLY'}
          contentId={complaining.reply?.id ?? complaining.reviewId}
          onSent={() => fillFlag(complaining.reviewId, complaining.reply)}
          // Sahip askıdaysa nedeni listenin yerinde yazar
          onGone={(error: AppError) =>
            void explainGone(isNotFound(error) ? 'İçerik kaldırıldığı için şikâyet edilemez.' : null)
          }
          onClose={(failed) => {
            setComplaining(null)
            if (failed) void reviews.refresh()
          }}
        />
      )}
    </div>
  )
}
