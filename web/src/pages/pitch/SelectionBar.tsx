import type { Slot } from '../../api/pitches'
import { Button } from '../../components/Button'
import { dayDate, hourRange, money } from '../../format/formats'
import { turkeyDay, turkeyHour } from '../../format/hourOptions'

interface Props {
  slot: Slot | null
  /** Saat ayrılamadıysa yalnız bu yazı durur. */
  error?: string
  busy: boolean
  onHold: (slot: Slot) => void
}

/** Seçili saat, fiyatı ve "Saati ayır". Dar ekranda sayfanın altında sabit durur. */
export function SelectionBar({ slot, error, busy, onHold }: Props) {
  if (error !== undefined) {
    return (
      <div className="selection-bar" role="alert">
        <p className="selection-error" data-testid="hold-error">
          {error}
        </p>
      </div>
    )
  }
  if (slot === null) return null
  return (
    <div className="selection-bar" data-testid="selection">
      <p className="selection-text">
        <span>
          {dayDate(turkeyDay(slot.startsAt))} · {hourRange(turkeyHour(slot.startsAt))}
        </span>
        <strong>{money(slot.price)}</strong>
      </p>
      <Button busy={busy} onClick={() => onHold(slot)} data-testid="hold">
        Saati ayır
      </Button>
    </div>
  )
}
