import { Lock } from 'lucide-react'
import { useState } from 'react'
import { dialogErrorText, type AppError } from '../../api/errors'
import type { UserSummary } from '../../api/users'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { DangerRow, RowCard } from '../../components/RowCard'
import { dateAt } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { UserTags } from './UserTags'
import { reactivateText } from './userTexts'

interface Props {
  user: UserSummary
  /** Askıya alma onayını bu pencerenin yerine açar. */
  onSuspend: () => void
  /** Hesabı yeniden açar ve pencereyi kapatır. Hata fırlatırsa pencere açık kalır. */
  onReactivate: () => Promise<void>
  onClose: () => void
}

/** Kullanıcının hesabı: askıya alma veya yeniden açma. */
export function UserDialog({ user, onSuspend, onReactivate, onClose }: Props) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<AppError | null>(null)

  const reactivate = async () => {
    setBusy(true)
    setError(null)
    try {
      await onReactivate()
    } catch (failure) {
      setError(failure as AppError)
    } finally {
      setBusy(false)
    }
  }

  const { suspendedAt, email } = user
  const note =
    suspendedAt === null ? email : `${email} · ${dateAt(turkeyDay(suspendedAt), turkeyToday())} askıya alındı`
  return (
    <Dialog title={user.fullName} onClose={() => !busy && onClose()} testId="user-dialog">
      <div className="user-dialog">
        <p className="dialog-note" data-testid="user-note">
          {note}
        </p>
        <UserTags user={user} inDialog />
        {suspendedAt === null ? (
          <RowCard>
            <DangerRow icon={Lock} label="Hesabı askıya al" onClick={onSuspend} testId="suspend" />
          </RowCard>
        ) : (
          <>
            <p className="info-box" data-testid="reactivate-info">
              {reactivateText(user)}
            </p>
            <DialogError text={error && dialogErrorText(error)} />
            <Button busy={busy} onClick={() => void reactivate()} data-testid="reactivate">
              Hesabı yeniden aç
            </Button>
          </>
        )}
      </div>
    </Dialog>
  )
}
