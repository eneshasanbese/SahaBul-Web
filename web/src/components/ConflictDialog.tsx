import { Calendar, ChevronRight, Phone, Timer } from 'lucide-react'
import { Link } from 'react-router'
import type { BookingConflict } from '../api/calendar'
import { money, shortDateTime, timeAt } from '../format/formats'
import { paths } from '../routing/pages'
import { Button } from './Button'
import { Dialog } from './Dialog'
import './conflict-dialog.css'

interface Props {
  title: string
  text: string
  conflicts: BookingConflict[]
  onClose: () => void
}

/** Sahadaki bir işlemi engelleyen rezervasyonlar ve ödemesi beklenen saatler (FR-21). */
export function ConflictDialog({ title, text, conflicts, onClose }: Props) {
  return (
    <Dialog title={title} onClose={onClose} testId="conflict-dialog">
      <p>{text}</p>
      <div className="conflicts">
        {conflicts.map((conflict) => (
          <ConflictRow key={conflict.bookingId} conflict={conflict} />
        ))}
      </div>
      <Button onClick={onClose} data-testid="close-conflicts">
        Tamam
      </Button>
    </Dialog>
  )
}

/** Rezervasyonun ayrıntısı açılır; ödemesi beklenen saatin ayrıntısı yoktur. */
function ConflictRow({ conflict }: { conflict: BookingConflict }) {
  const { bookingId, source, startsAt, customerName, price, holdExpiresAt } = conflict
  const byPhone = source === 'PHONE'
  const Icon = holdExpiresAt !== null ? Timer : byPhone ? Phone : Calendar
  const text =
    holdExpiresAt !== null
      ? `Ödeme bekliyor · En geç ${timeAt(holdExpiresAt)} boşalır`
      : `${customerName} · ${byPhone ? 'Telefon' : 'Uygulama'} · ${money(price)}`
  const content = (
    <>
      <span className="conflict-icon">
        <Icon size={16} aria-hidden />
      </span>
      <span className="conflict-texts">
        <strong>{shortDateTime(startsAt)}</strong>
        <span>{text}</span>
      </span>
    </>
  )
  const testId = `conflict-${bookingId}`
  if (holdExpiresAt !== null) {
    return (
      <div className="conflict" data-testid={testId}>
        {content}
      </div>
    )
  }
  return (
    <Link to={`${paths.bookings}/${bookingId}`} className="conflict" data-testid={testId}>
      {content}
      <ChevronRight size={16} aria-hidden />
    </Link>
  )
}
