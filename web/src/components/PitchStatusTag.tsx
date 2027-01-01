import type { PitchStatus } from '../api/businesses'
import { Tag } from './Tag'

const tags: Record<PitchStatus, { tone: 'positive' | 'neutral' | 'negative'; label: string }> = {
  UNPUBLISHED: { tone: 'neutral', label: 'Yayında değil' },
  HOURS_MISSING: { tone: 'negative', label: 'Çalışma saati eksik' },
  PRICES_MISSING: { tone: 'negative', label: 'Fiyat eksik' },
  PUBLISHED: { tone: 'positive', label: 'Yayında' },
}

/** Sahanın yayın durumu. */
export function PitchStatusTag({ status }: { status: PitchStatus }) {
  return <Tag tone={tags[status].tone}>{tags[status].label}</Tag>
}
