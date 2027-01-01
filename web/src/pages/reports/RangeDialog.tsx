import { useState } from 'react'
import type { DayRange } from '../../api/reports'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { MonthCalendar } from '../../components/MonthCalendar'
import { dateText } from '../../format/formats'
import { turkeyToday } from '../../format/hourOptions'

interface Props {
  /** Pencere bu aralık seçili açılır. */
  initial: DayRange
  onApply: (range: DayRange) => void
  onClose: () => void
}

/** Takvimden önce başlangıç, sonra bitiş günü seçilir. */
export function RangeDialog({ initial, onApply, onClose }: Props) {
  const [today] = useState(turkeyToday)
  const [from, setFrom] = useState(initial.from)
  /** Yalnız başlangıç seçiliyse `null`; o zaman tek gündür. */
  const [to, setTo] = useState<string | null>(initial.to)
  const end = to ?? from

  const choose = (day: string) => {
    if (to !== null || day < from) {
      setFrom(day)
      setTo(null)
    } else {
      setTo(day)
    }
  }

  return (
    <Dialog title="Aralık seç" onClose={onClose} testId="range-dialog">
      <p className="dialog-note" aria-live="polite" data-testid="range-note">
        {from === end ? dateText(from, today) : `${dateText(from, today)} – ${dateText(end, today)}`}
      </p>
      <div className="dialog-form">
        <MonthCalendar today={today} value={from} end={end} max={today} onChange={choose} />
        <Button onClick={() => onApply({ from, to: end })} data-testid="apply-range">
          Uygula
        </Button>
      </div>
    </Dialog>
  )
}
