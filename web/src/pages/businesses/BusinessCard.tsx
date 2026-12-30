import { ChevronRight } from 'lucide-react'
import type { BusinessCardData } from '../../api/businesses'
import { Tag } from '../../components/Tag'
import { countText, dateText } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import type { BusinessTab } from './businessTabs'

interface Props {
  business: BusinessCardData
  tab: BusinessTab
  onClick: () => void
}

/** Listedeki işletme; basınca penceresi açılır. */
export function BusinessCard({ business, tab, onClick }: Props) {
  const tag = tab === 'rejected' ? 'Reddedildi' : tab === 'approved' && business.ownerSuspended ? 'Sahibi askıda' : null
  return (
    <button type="button" className="card business-card" onClick={onClick} data-testid={`business-${business.id}`}>
      <span className="business-card-texts">
        <strong>{business.name}</strong>
        <span className="business-card-place">
          {business.districtName}, {business.provinceName}
        </span>
        <span className="business-card-owner">
          {business.ownerName} · {detailOf(business, tab)}
        </span>
        {tag !== null && (
          <span className="business-card-tag">
            <Tag tone="negative">{tag}</Tag>
          </span>
        )}
      </span>
      <ChevronRight size={16} aria-hidden />
    </button>
  )
}

function detailOf({ pitchCount, submittedAt, decidedAt }: BusinessCardData, tab: BusinessTab): string {
  if (tab === 'approved') return pitchCount === 0 ? 'Henüz saha yok' : `${countText(pitchCount)} saha`
  return dateText(turkeyDay(tab === 'rejected' && decidedAt !== null ? decidedAt : submittedAt), turkeyToday())
}
