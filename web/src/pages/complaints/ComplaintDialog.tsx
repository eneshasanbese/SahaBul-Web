import { useState } from 'react'
import { loadComplaint, type ComplaintCardData, type ComplaintDetail } from '../../api/complaints'
import { dialogErrorText, shortErrorText, type AppError } from '../../api/errors'
import { useLoad } from '../../api/useLoad'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { InfoCard, type Info } from '../../components/InfoCard'
import { QuoteBox } from '../../components/QuoteBox'
import { ReplyText, ReviewCard } from '../../components/ReviewCard'
import { Spinner } from '../../components/Spinner'
import { contentTitle, othersText, reasonTexts, removeLabels, typeTexts } from '../../format/complaintTexts'
import { dateText } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { AdCard } from '../ads/AdCard'
import { ResultTag } from './ComplaintCard'

interface Props {
  complaint: ComplaintCardData
  /** Şikâyeti reddeder ve pencereyi kapatır. Hata fırlatırsa pencere açık kalır. */
  onReject: () => Promise<void>
  /** İçeriği kaldırma onayını bu pencerenin yerine açar. */
  onRemove: (complaint: ComplaintDetail) => void
  /** `resolved`: listede bekliyor görünen şikâyet sonuçlanmış. */
  onClose: (resolved: boolean) => void
}

/** Şikâyetin ayrıntısı. Düğmeler karttaki değil, şikâyetin şu anki durumuna göredir. */
export function ComplaintDialog({ complaint, onReject, onRemove, onClose }: Props) {
  const { load, reload } = useLoad(`complaint ${complaint.id}`, () => loadComplaint(complaint.id))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<AppError | null>(null)

  const reject = async () => {
    setBusy(true)
    setError(null)
    try {
      await onReject()
    } catch (failure) {
      setError(failure as AppError)
    } finally {
      setBusy(false)
    }
  }

  const close = () => {
    if (busy) return
    onClose(complaint.result === null && load.status === 'ready' && load.data.result !== null)
  }

  const others = load.status === 'ready' && load.data.result === null ? othersText(load.data) : null
  return (
    <Dialog title={`${typeTexts[complaint.type]} şikâyeti`} onClose={close} testId="complaint-dialog">
      {load.status === 'ready' ? (
        <>
          {load.data.result !== null && <ResultTag result={load.data.result} />}
          <div className="dialog-parts">
            <InfoCard items={infoOf(load.data)} />
            <h3 className="section-title">{contentTitle(load.data.type)}</h3>
            <Content complaint={load.data} />
            {others !== null && (
              <p className="info-box" data-testid="others">
                {others}
              </p>
            )}
          </div>
          {load.data.result === null && (
            <div className="dialog-actions">
              <DialogError text={error && dialogErrorText(error)} />
              <div>
                <Button variant="secondary" busy={busy} onClick={() => void reject()} data-testid="reject">
                  Şikâyeti reddet
                </Button>
                <Button variant="secondary" disabled={busy} onClick={() => onRemove(load.data)} data-testid="remove">
                  {removeLabels[load.data.type]}
                </Button>
              </div>
            </div>
          )}
        </>
      ) : (
        <div className="dialog-wait">
          {load.status === 'loading' ? (
            <Spinner size={22} />
          ) : (
            <p data-testid="complaint-error">
              {shortErrorText(load.error)}
              <button type="button" className="link-button" onClick={reload}>
                Yeniden dene
              </button>
            </p>
          )}
        </div>
      )}
    </Dialog>
  )
}

function infoOf({ reason, description, reporterName, createdAt, resolvedAt }: ComplaintDetail): Info[] {
  const today = turkeyToday()
  const items: Info[] = [{ name: 'reason', label: 'Neden', value: reasonTexts[reason] }]
  if (description !== null) items.push({ name: 'description', label: 'Açıklama', value: description, freeText: true })
  items.push({
    name: 'reporter',
    label: 'Şikâyet eden',
    value: `${reporterName}, ${dateText(turkeyDay(createdAt), today)}`,
  })
  if (resolvedAt !== null) {
    items.push({ name: 'resolved', label: 'Sonuçlandı', value: dateText(turkeyDay(resolvedAt), today) })
  }
  return items
}

/** Şikâyet edilen yorum, cevap veya ilan. */
function Content({ complaint: { businessName, pitchName, review, reply, ad } }: { complaint: ComplaintDetail }) {
  const today = turkeyToday()
  if (ad !== null) {
    const items: Info[] = [{ name: 'ad-owner', label: 'İlanı açan', value: ad.ownerName }]
    if (ad.note !== null) items.push({ name: 'ad-note', label: 'Not', value: ad.note, freeText: true })
    return (
      <>
        <AdCard ad={ad.card} linked={false} />
        <InfoCard items={items} />
      </>
    )
  }
  return (
    <>
      {reply !== null && (
        <div className="card review-card" data-testid="reported-reply">
          <ReplyText reply={reply} today={today} />
        </div>
      )}
      {reply !== null && review !== null && (
        <>
          <p className="dialog-note">Şu yoruma yazıldı:</p>
          <QuoteBox author={review.authorName} text={review.comment} />
        </>
      )}
      {reply === null && review !== null && <ReviewCard review={review} today={today} />}
      <p className="dialog-note">
        {businessName} · {pitchName}
      </p>
    </>
  )
}
