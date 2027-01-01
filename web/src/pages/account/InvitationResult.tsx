import { Calendar, Clock, LogIn, Mail, UserCheck, Users, UserX, type LucideIcon } from 'lucide-react'
import type { ApiError } from '../../api/errors'
import type { Blocker } from '../../api/invitations'
import { Button } from '../../components/Button'
import { RecordRow } from '../../components/RecordRow'
import { StatusView } from '../../components/StatusView'
import { shortDateTime } from '../../format/formats'

/** Kod doğruyken davetin neden kabul edilemediği. */
export type Result = { code: string } | { blockers: Blocker[] }

interface Refusal {
  icon: LucideIcon
  title: string
  text: string
}

const cannotJoin = (text: string): Refusal => ({
  icon: UserX,
  title: 'Daveti kabul edemezsin',
  text,
})

/** Backend'in hata kodu → görünüm (docs/05, Ekran 4). */
const refusals: Record<string, Refusal> = {
  LOGIN_REQUIRED: {
    icon: LogIn,
    title: 'Önce giriş yap',
    text: 'Bu e-postayla oyuncu hesabın var. Giriş yapınca davete buradan devam edersin.',
  },
  INVITATION_FULL: {
    icon: Users,
    title: 'Kontenjan doldu',
    text: 'Aranan çalışan sayısı tamamlandı. Hesabında bir şey değişmedi.',
  },
  OWNER_CANNOT_JOIN: cannotJoin('Bu e-postayla işletme hesabın var. İşletme hesabı çalışan olamaz.'),
  ADMIN_CANNOT_JOIN: cannotJoin('Yönetici hesabı çalışan olamaz.'),
  ALREADY_WORKING: cannotJoin('Zaten bir işletmede çalışıyorsun. Önce oradan ayrılman gerekiyor.'),
  ACCOUNT_SUSPENDED: cannotJoin('Hesabın askıya alındı.'),
  INVITATION_UNAVAILABLE: cannotJoin('Bu davet şu an kabul edilemez. Davet eden işletmeyle görüş.'),
}

/** Hatanın kendi görünümü yoksa `null`; form alanında veya şeritte yazar. */
export function resultOf(error: ApiError): Result | null {
  if (error.code === 'INVITATION_BLOCKED') return { blockers: error.body.blockers as Blocker[] }
  return error.code in refusals ? { code: error.code } : null
}

const blockerKinds: Record<Blocker['type'], { icon: LucideIcon; title: string }> = {
  HOLD: { icon: Clock, title: 'Ayırdığın saat' },
  BOOKING: { icon: Calendar, title: 'Gelecek rezervasyon' },
  AD: { icon: Users, title: 'Açık ilan' },
  JOIN_REQUEST: { icon: Mail, title: 'Cevaplanmamış istek' },
  PARTICIPATION: { icon: UserCheck, title: 'Katılacağın maç' },
}

interface Props {
  result: Result
  onLogin: () => void
  onClose: () => void
}

export function InvitationResult({ result, onLogin, onClose }: Props) {
  const okButton = (
    <Button onClick={onClose} data-testid="close-result">
      Tamam
    </Button>
  )
  if ('blockers' in result) {
    return (
      <div className="auth-form" data-testid="blockers">
        <p className="auth-text">
          <strong>Daveti henüz kabul edemezsin.</strong> Önce bunların bitmesi gerekiyor:
        </p>
        {result.blockers.map(({ type, businessName, pitchName, startsAt }, index) => (
          <RecordRow
            key={index}
            {...blockerKinds[type]}
            text={`${businessName} · ${pitchName} · ${shortDateTime(startsAt)}`}
            testId={`blocker-${index}`}
          />
        ))}
        {okButton}
      </div>
    )
  }
  return (
    <StatusView {...refusals[result.code]!} testId="result">
      {result.code === 'LOGIN_REQUIRED' ? (
        <Button onClick={onLogin} data-testid="go-login">
          Giriş yap
        </Button>
      ) : (
        okButton
      )}
    </StatusView>
  )
}
