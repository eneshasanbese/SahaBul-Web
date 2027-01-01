import { Mail, X } from 'lucide-react'
import type { Recipient } from '../../api/staff'
import { Dialog } from '../../components/Dialog'
import { ActionRow, DangerRow, RowCard } from '../../components/RowCard'
import { dateUntil } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { recipientStatuses } from './recipientStatus'

interface Props {
  recipient: Recipient
  /** Davetin son geçerli anı. */
  expiresAt: string
  /** Kod gönderiliyor; pencere kapanmaz. */
  busy: boolean
  onResend: () => void
  /** Onayı bu pencerenin yerine açar. */
  onCancelInvitation: () => void
  onClose: () => void
}

/** Davet edilen kişiye yeni kod gönderme veya davetini iptal etme. */
export function RecipientDialog({ recipient, expiresAt, busy, onResend, onCancelInvitation, onClose }: Props) {
  const { fullName, email, status } = recipient
  return (
    <Dialog title={fullName} onClose={() => !busy && onClose()} testId="recipient-dialog">
      <div className="dialog-parts">
        <p className="dialog-note" data-testid="recipient-note">
          {email} · {recipientStatuses[status].text} · {dateUntil(turkeyDay(expiresAt), turkeyToday())}
        </p>
        <RowCard>
          <ActionRow icon={Mail} label="Yeni kod gönder" onClick={onResend} busy={busy} testId="resend" />
          <DangerRow
            icon={X}
            label="Daveti iptal et"
            onClick={onCancelInvitation}
            disabled={busy}
            testId="cancel-invitation"
          />
        </RowCard>
      </div>
    </Dialog>
  )
}
