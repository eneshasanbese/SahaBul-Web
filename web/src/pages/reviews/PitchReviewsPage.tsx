import { MessageSquare } from 'lucide-react'
import { useState } from 'react'
import { generatePath, useParams } from 'react-router'
import { isNotFound } from '../../api/errors'
import type { PitchReview, PitchReviews } from '../../api/pitches'
import { usePagedList } from '../../api/usePagedList'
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
  const { showInfo } = useStrip()
  const goBack = useGoBack(generatePath(isStaff ? paths.editPitch : paths.pitch, { pitchId: String(pitchId) }))
  useOnReturn(() => void reviews.refresh())

  const open = useIsOpen()

  const explainGone = async () => {
    setReplyingTo(null)
    await reviews.refresh()
    // Saha da yayından kalktıysa listenin yerinde zaten nedeni yazar
    if (open.current && reviews.dataNow() !== null) showInfo('Yorum kaldırıldığı için cevap yazılamaz.')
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
          <ReviewCard review={review} today={today} onReply={canReply ? () => setReplyingTo(review) : undefined} />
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
          onGone={() => void explainGone()}
          onClose={(failed) => {
            setReplyingTo(null)
            // Bağlantı koptuğunda cevap kaydedilmiş olabilir
            if (failed) void reviews.refresh()
          }}
        />
      )}
    </div>
  )
}
