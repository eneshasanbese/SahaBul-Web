import { ChevronRight } from 'lucide-react'
import type { Recipient, StaffInvitation } from '../../api/staff'
import { Tag } from '../../components/Tag'
import { dateAt, dateUntil } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { recipientStatuses } from './recipientStatus'

interface Props {
  invitation: StaffInvitation
  onSelect: (recipient: Recipient) => void
}

/** Davetin aradığı sayı, durumu ve davet edilen kişiler. */
export function InvitationCard({ invitation, onSelect }: Props) {
  const { id, wantedCount, status, recipients } = invitation
  return (
    <section className="card invitation" data-testid={`invitation-${id}`}>
      <header className="invitation-header">
        <div>
          <h3>{wantedCount} çalışan aranıyor</h3>
          <p>{summaryOf(invitation)}</p>
        </div>
        <Tag tone={status === 'OPEN' ? 'positive' : 'neutral'} testId={`invitation-status-${id}`}>
          {statusTexts[status]}
        </Tag>
      </header>
      {recipients.map((recipient) => (
        <RecipientRow key={recipient.id} recipient={recipient} onSelect={() => onSelect(recipient)} />
      ))}
    </section>
  )
}

const statusTexts: Record<StaffInvitation['status'], string> = {
  OPEN: 'Açık',
  FULL: 'Doldu',
  EXPIRED: 'Süresi doldu',
}

/** "1 kişi kabul etti · 29 Aralık'a kadar" */
function summaryOf({ acceptedCount, status, expiresAt }: StaffInvitation): string {
  const accepted = acceptedCount === 0 ? 'Kimse kabul etmedi' : `${acceptedCount} kişi kabul etti`
  const lastDay = turkeyDay(expiresAt)
  if (status === 'OPEN') return `${accepted} · ${dateUntil(lastDay, turkeyToday())}`
  return status === 'EXPIRED' ? `${accepted} · ${dateAt(lastDay, turkeyToday())} bitti` : accepted
}

/** Yapılacak işlem kalmadıysa basılmaz. */
function RecipientRow({ recipient, onSelect }: { recipient: Recipient; onSelect: () => void }) {
  const { id, fullName, email, status } = recipient
  const { text, tone, open } = recipientStatuses[status]
  const content = (
    <>
      <span className="recipient-text">
        <strong>{fullName}</strong>
        <span>{email}</span>
      </span>
      <Tag tone={tone} testId={`recipient-status-${id}`}>
        {text}
      </Tag>
      {open && <ChevronRight size={16} aria-hidden />}
    </>
  )
  const testId = `recipient-${id}`
  if (!open) {
    return (
      <div className="recipient" data-testid={testId}>
        {content}
      </div>
    )
  }
  return (
    <button type="button" className="recipient" onClick={onSelect} data-testid={testId}>
      {content}
    </button>
  )
}
