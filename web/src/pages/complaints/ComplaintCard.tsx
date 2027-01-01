import { ChevronRight } from 'lucide-react'
import type { ComplaintCardData, ComplaintResult } from '../../api/complaints'
import { QuoteBox } from '../../components/QuoteBox'
import { Tag } from '../../components/Tag'
import { reasonTexts, typeTexts } from '../../format/complaintTexts'
import { dateText, shortDateTime } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'

/** Listedeki şikâyet; sonuçlandıysa sonucun tarihi ve etiketi yazar. */
export function ComplaintCard({ complaint, onClick }: { complaint: ComplaintCardData; onClick: () => void }) {
  const { id, type, reason, reporterName, createdAt, result, resolvedAt, authorName, text } = complaint
  const time = resolvedAt ?? createdAt
  return (
    <button type="button" className="card complaint-card" onClick={onClick} data-testid={`complaint-${id}`}>
      <span className="complaint-card-row">
        <Tag tone="neutral">{typeTexts[type]}</Tag>
        <strong>{reasonTexts[reason]}</strong>
        <time dateTime={time}>{dateText(turkeyDay(time), turkeyToday())}</time>
      </span>
      <QuoteBox author={authorName} text={text ?? matchText(complaint)} />
      <span className="complaint-card-row">
        <span className="complaint-card-reporter">Şikâyet eden: {reporterName}</span>
        {result !== null && <ResultTag result={result} />}
        <ChevronRight size={16} aria-hidden />
      </span>
    </button>
  )
}

/** Notsuz ilanın metni: "Örnek Halı Saha, Cmt 26 Ara, 22:00". */
function matchText({ businessName, startsAt }: ComplaintCardData): string {
  return startsAt === null ? businessName : `${businessName}, ${shortDateTime(startsAt)}`
}

export function ResultTag({ result }: { result: ComplaintResult }) {
  return result === 'CONTENT_REMOVED' ? (
    <Tag tone="negative" testId="result">
      İçerik kaldırıldı
    </Tag>
  ) : (
    <Tag tone="neutral" testId="result">
      Reddedildi
    </Tag>
  )
}
