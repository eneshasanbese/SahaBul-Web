import { UserMinus, Users } from 'lucide-react'
import { useRef, useState } from 'react'
import { hasCode, type AppError } from '../../api/errors'
import { cancelInvitation, loadStaff, removeEmployee, resendCode } from '../../api/staff'
import type { Employee, Recipient, Staff } from '../../api/staff'
import { useLiveLoad } from '../../api/useLiveLoad'
import { Button } from '../../components/Button'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { ErrorView } from '../../components/ErrorView'
import { PageHeader } from '../../components/PageHeader'
import { PersonRow } from '../../components/PersonRow'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { useIsOpen } from '../../components/useIsOpen'
import { dateSince, possessive } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useGoBack } from '../../routing/useGoBack'
import { useOnReturn } from '../../routing/useOnReturn'
import { InvitationCard } from './InvitationCard'
import { InviteDialog } from './InviteDialog'
import { RecipientDialog } from './RecipientDialog'
import './employees.css'

type OpenDialog =
  | { type: 'invite' }
  | { type: 'recipient'; recipient: Recipient; expiresAt: string }
  | { type: 'cancel'; recipient: Recipient }
  | { type: 'remove'; employee: Employee }

/** Ekran 20: Çalışanlar (FR-13, FR-14). */
export function EmployeesPage() {
  const { load, reload, refresh, setData } = useLiveLoad('staff', loadStaff)
  const [dialog, setDialog] = useState<OpenDialog | null>(null)
  const [resending, setResending] = useState(false)
  /** Onaylanan işlem hata verdi; sonucu belli olmadığı için pencere kapanınca liste yenilenir. */
  const failed = useRef(false)
  const open = useIsOpen()
  const goBack = useGoBack(paths.account)
  const { showInfo, showError } = useStrip()
  useOnReturn(refresh)

  const close = () => {
    setDialog(null)
    if (failed.current) refresh()
    failed.current = false
  }

  const update = (staff: Staff) => {
    failed.current = false
    setData(() => staff)
    setDialog(null)
  }

  const showChanged = () => {
    setDialog(null)
    failed.current = false
    refresh()
    showInfo('Davetin durumu değişti.')
  }

  const invited = (staff: Staff) => {
    update(staff)
    const notSent = staff.invitations[0]?.recipients.filter(({ status }) => status === 'NOT_SENT').length ?? 0
    if (notSent > 0) showInfo(`${notSent} kişiye kod gönderilemedi.`)
  }

  const resend = async (recipient: Recipient) => {
    setResending(true)
    try {
      const staff = await resendCode(recipient.id)
      if (!open.current) return
      update(staff)
      showInfo('Yeni kod gönderildi.')
    } catch (error) {
      if (!open.current) return
      if (hasCode(error, 'INVITATION_CHANGED')) {
        showChanged()
        return
      }
      setDialog(null)
      // Eski kod geçersiz kaldı; kişinin durumu değişmiş olabilir
      refresh()
      const text = hasCode(error, 'EMAIL_NOT_SENT') ? 'Kod gönderilemedi.' : undefined
      showError(error as AppError, () => void resend(recipient), text)
    } finally {
      setResending(false)
    }
  }

  /** Onay penceresindeki işlem; hata fırlatırsa pencere açık kalır. */
  const confirm = async (request: () => Promise<Staff>) => {
    try {
      const staff = await request()
      if (open.current) update(staff)
    } catch (error) {
      if (hasCode(error, 'INVITATION_CHANGED')) {
        if (open.current) showChanged()
        return
      }
      failed.current = true
      throw error
    }
  }

  const content = () => {
    if (load.status === 'error') return <ErrorView error={load.error} onRetry={reload} />
    if (load.status === 'loading') return <LoadingStaff />
    const { employees, invitations } = load.data
    if (employees.length === 0 && invitations.length === 0) {
      return (
        <StatusView
          testId="empty"
          icon={Users}
          title="Henüz çalışanın yok"
          text="Davet ettiğin kişiler kabul edince takvimi seninle birlikte yönetir."
        />
      )
    }
    return (
      <>
        <h2 className="section-title" data-testid="employees-title">
          {employees.length === 0 ? 'Çalışanlar' : `Çalışanlar (${employees.length})`}
        </h2>
        {employees.length === 0 ? (
          <p className="employees-note" data-testid="no-employees">
            Henüz kabul eden yok.
          </p>
        ) : (
          <div className="card" data-testid="employees">
            {employees.map((employee) => (
              <PersonRow
                key={employee.id}
                name={employee.fullName}
                description={employee.email}
                note={dateSince(turkeyDay(employee.startedAt), turkeyToday())}
                testId={`employee-${employee.id}`}
                action={
                  <button
                    type="button"
                    className="icon-button icon-button-danger"
                    onClick={() => setDialog({ type: 'remove', employee })}
                    aria-label={`Çıkar: ${employee.fullName}`}
                    data-testid={`remove-${employee.id}`}
                  >
                    <UserMinus size={18} aria-hidden />
                  </button>
                }
              />
            ))}
          </div>
        )}
        {invitations.length > 0 && <h2 className="section-title">Davetler</h2>}
        {invitations.map((invitation) => (
          <InvitationCard
            key={invitation.id}
            invitation={invitation}
            onSelect={(recipient) =>
              setDialog({
                type: 'recipient',
                recipient,
                expiresAt: invitation.expiresAt,
              })
            }
          />
        ))}
      </>
    )
  }

  return (
    <div className="employees-page">
      <PageHeader
        title="Çalışanlar"
        onBack={goBack}
        trailing={
          load.status === 'ready' && (
            <Button onClick={() => setDialog({ type: 'invite' })} data-testid="invite">
              Çalışan davet et
            </Button>
          )
        }
      />
      {content()}
      {dialog?.type === 'invite' && load.status === 'ready' && (
        <InviteDialog staff={load.data} onInvited={invited} onClose={close} />
      )}
      {dialog?.type === 'recipient' && (
        <RecipientDialog
          recipient={dialog.recipient}
          expiresAt={dialog.expiresAt}
          busy={resending}
          onResend={() => void resend(dialog.recipient)}
          onCancelInvitation={() => setDialog({ type: 'cancel', recipient: dialog.recipient })}
          onClose={close}
        />
      )}
      {dialog?.type === 'cancel' && (
        <ConfirmDialog
          title={`${possessive(dialog.recipient.fullName)} daveti iptal edilsin mi?`}
          text="Kodu geçersiz olur. Diğer kişilerin daveti sürer, aradığın çalışan sayısı değişmez."
          confirmLabel="Daveti iptal et"
          cancelLabel="Vazgeç"
          onConfirm={() => confirm(() => cancelInvitation(dialog.recipient.id))}
          onCancel={close}
        />
      )}
      {dialog?.type === 'remove' && (
        <ConfirmDialog
          title={`${dialog.employee.fullName} çıkarılsın mı?`}
          text="İşletmene erişimi hemen kesilir. Yaptığı işlemlerin kayıtları kalır. Yerine birini almak için yeni davet açmalısın."
          confirmLabel="Çıkar"
          cancelLabel="Vazgeç"
          onConfirm={() => confirm(() => removeEmployee(dialog.employee.id))}
          onCancel={close}
        />
      )}
    </div>
  )
}

function LoadingStaff() {
  return (
    <div className="employees-loading" role="status" aria-label="Yükleniyor">
      <Skeleton height={64} />
      <Skeleton height={64} />
      <Skeleton width={110} height={22} radius={6} />
      <Skeleton height={230} />
    </div>
  )
}
