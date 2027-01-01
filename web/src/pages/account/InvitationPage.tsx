import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { login, type OpenedSession } from '../../api/auth'
import { ApiError, hasCode, type AppError } from '../../api/errors'
import { acceptAsPlayer, acceptInvitation, verifyInvitation } from '../../api/invitations'
import { Button } from '../../components/Button'
import { CodeField, PasswordField, PhoneField, TextField } from '../../components/fields'
import { LeaveGuard } from '../../components/LeaveGuard'
import { fieldRules } from '../../forms/fieldRules'
import { useForm } from '../../forms/useForm'
import { paths } from '../../routing/pages'
import { useGoBack } from '../../routing/useGoBack'
import { forgetInvitation, invitationCodeOf, keepInvitation } from '../../session/pendingInvitation'
import { useSession } from '../../session/SessionProvider'
import { AuthCard } from './AuthCard'
import { InvitationResult, resultOf, type Result } from './InvitationResult'
import { StepHeader } from './StepHeader'

const TITLE = 'Daveti kabul et'

const codeErrors = (error: ApiError) =>
  error.code === 'INVALID_CODE' ? { code: 'Kod yanlış veya süresi dolmuş.' } : undefined

/** Ekran 4: Daveti kabul et (FR-67). */
export function InvitationPage() {
  const { user } = useSession()
  // Açılırken belirlenir; kabul edince oturum değişse de sayfa kapanana kadar aynı form kalır
  const [playerEmail] = useState(user?.email)
  return playerEmail === undefined ? <GuestInvitation /> : <PlayerInvitation email={playerEmail} />
}

/** Giriş yapmış oyuncu yalnız kodu yazar. */
function PlayerInvitation({ email }: { email: string }) {
  // Davet için giriş yaptıysa kodu yeniden yazmaz
  const [code, setCode] = useState(() => invitationCodeOf(email))
  const [result, setResult] = useState<Result | null>(null)
  const { expire } = useSession()
  const goBack = useGoBack(paths.account)
  const { formRef, errors, busy, send, clearErrors } = useForm()
  useEffect(forgetInvitation, [])

  const accept = (event: FormEvent) => {
    event.preventDefault()
    void send({
      checks: { code: fieldRules.code(code) },
      request: () => acceptAsPlayer(code),
      // Rolü değişen kişinin oturumlarını backend kapattı
      onSuccess: expire,
      onError: (error) => showResult(error, setResult),
      fieldErrorsOf: codeErrors,
    })
  }

  if (result !== null) return <ResultCard result={result} onLogin={goBack} onClose={goBack} />
  return (
    <AuthCard compactBrand>
      <form ref={formRef} className="auth-form" onSubmit={accept} noValidate data-testid="player-invitation-form">
        <StepHeader title={TITLE} onBack={goBack} disabled={busy} />
        <p className="auth-text">Davet e-postasındaki kodu gir.</p>
        <InvitationCode
          value={code}
          onChange={(value) => {
            setCode(value)
            clearErrors('code')
          }}
          error={errors.code}
        />
        <p className="info-box">
          Kabul edince hesabın çalışan hesabına döner. Parolan değişmez, yeniden giriş yaparsın.
        </p>
        <Button type="submit" busy={busy} data-testid="submit">
          Çalışan olarak katıl
        </Button>
      </form>
      <LeaveGuard dirty={false} busy={busy} text="" />
    </AuthCard>
  )
}

/** Kodu doğrulanan kişi; `asksPhone`, hesabı yoksa veya kaydı tamamlanmadıysa `true`. */
interface Verified {
  email: string
  code: string
  asksPhone: boolean
}

/**
 * Girişsiz kişi önce e-postasını ve kodu, kod doğruysa hesabının bilgilerini yazar. Adım, Kayıt'taki gibi tarayıcı
 * geçmişinde tutulur.
 */
function GuestInvitation() {
  const [email, setEmail] = useState('')
  const [code, setCode] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  /** Sayfa yenilenince silinir ve 1. adım açılır. */
  const [verified, setVerified] = useState<Verified | null>(null)
  const [result, setResult] = useState<Result | null>(null)
  /** Kabulün cevabı gelmedi; backend daveti kabul etmiş olabilir. */
  const mayBeAccepted = useRef(false)
  const leaving = useRef(false)
  const navigate = useNavigate()
  const location = useLocation()
  const goBack = useGoBack(paths.login)
  const { start } = useSession()
  const { formRef, errors, busy, send, clearErrors } = useForm()

  const verify = (event: FormEvent) => {
    event.preventDefault()
    const address = email.trim()
    void send({
      checks: { email: fieldRules.email(email), code: fieldRules.code(code) },
      request: () => verifyInvitation(address, code),
      onSuccess: ({ nextStep }) => {
        if (nextStep === 'LOGIN') {
          setResult({ code: 'LOGIN_REQUIRED' })
          return
        }
        mayBeAccepted.current = false
        setVerified({
          email: address,
          code,
          asksPhone: nextStep === 'REGISTER',
        })
        navigate(location.pathname, { state: { step: 2 } })
      },
      onError: (error) => showResult(error, setResult),
      fieldErrorsOf: codeErrors,
    })
  }

  const join = async ({ email: address, code: validCode, asksPhone }: Verified): Promise<OpenedSession> => {
    try {
      return await acceptInvitation(address, validCode, asksPhone ? `+90${phone}` : null, password)
    } catch (error) {
      if (!(error instanceof ApiError)) mayBeAccepted.current = true
      // Önceki deneme kabul edilmiş ama cevabı gelmemişti; az önce belirlediği parolayla girişi açılır
      if (mayBeAccepted.current && hasCode(error, 'ALREADY_WORKING')) {
        return await login(address, password).catch((loginError: unknown) => {
          throw loginError instanceof ApiError ? error : loginError
        })
      }
      throw error
    }
  }

  const accept = (event: FormEvent, person: Verified) => {
    event.preventDefault()
    void send({
      checks: {
        phone: person.asksPhone ? fieldRules.phone(`+90${phone}`) : null,
        password: fieldRules.newPassword(password),
      },
      request: () => join(person),
      onSuccess: (session) => {
        leaving.current = true
        start(session.token, session.account)
      },
      onError: (error) => {
        if (!showResult(error, setResult)) return false
        // Sonuç 1. adımın yerinde durur; "Tamam" önceki sayfaya döner
        navigate(-1)
        return true
      },
      fieldErrorsOf: codeErrors,
      // Kod bu arada geçersiz olduysa kod adımına dönülür
      onFieldErrors: (fieldErrors) => {
        if (fieldErrors.code !== undefined) navigate(-1)
      },
    })
  }

  const openLogin = () => {
    keepInvitation(email.trim(), code)
    // Giriş yapınca bu sayfa yeniden açılır; geçmişte iki kez durmaz
    navigate(paths.login, { replace: true })
  }

  if (result !== null) return <ResultCard result={result} onLogin={openLogin} onClose={goBack} />

  if (verified !== null && location.state?.step === 2) {
    return (
      <AuthCard compactBrand>
        <form
          key="account"
          ref={formRef}
          className="auth-form"
          onSubmit={(event) => accept(event, verified)}
          noValidate
          data-testid="join-form"
        >
          <StepHeader title={TITLE} step={2} steps={2} onBack={() => navigate(-1)} disabled={busy} />
          <p className="auth-text">
            {verified.asksPhone
              ? 'Kod doğrulandı. Şimdi telefonunu ve parolanı yaz.'
              : 'Kod doğrulandı. Şimdi yeni parolanı yaz.'}
          </p>
          {verified.asksPhone && (
            <PhoneField
              name="phone"
              label="Telefon"
              value={phone}
              onChange={(value) => {
                setPhone(value)
                clearErrors('phone')
              }}
              error={errors.phone}
            />
          )}
          <PasswordField
            name="password"
            label={verified.asksPhone ? 'Parola' : 'Yeni parola'}
            autoComplete="new-password"
            helper="En az 8 karakter, bir harf ve bir rakam"
            value={password}
            onChange={(value) => {
              setPassword(value)
              clearErrors('password')
            }}
            error={errors.password}
          />
          <Button type="submit" busy={busy} data-testid="submit">
            Çalışan olarak katıl
          </Button>
        </form>
        <LeaveGuard dirty={false} busy={busy} text="" leaving={leaving} />
      </AuthCard>
    )
  }

  return (
    <AuthCard compactBrand>
      <form key="code" ref={formRef} className="auth-form" onSubmit={verify} noValidate data-testid="invitation-form">
        <StepHeader title={TITLE} step={1} steps={2} onBack={goBack} disabled={busy} />
        <p className="auth-text">Davet e-postasındaki kodu gir.</p>
        <TextField
          name="email"
          label="E-posta"
          type="email"
          autoComplete="username"
          value={email}
          onChange={(value) => {
            setEmail(value)
            clearErrors('email')
          }}
          error={errors.email}
        />
        <InvitationCode
          value={code}
          onChange={(value) => {
            setCode(value)
            clearErrors('code')
          }}
          error={errors.code}
          // Önce e-posta yazılır
          autoFocus={false}
        />
        <Button type="submit" busy={busy} data-testid="submit">
          Devam et
        </Button>
      </form>
    </AuthCard>
  )
}

/** Hatanın kendi görünümü varsa onu açar ve `true` döndürür. */
function showResult(error: AppError, setResult: (result: Result) => void): boolean {
  const result = error instanceof ApiError ? resultOf(error) : null
  if (result === null) return false
  setResult(result)
  return true
}

function ResultCard({ result, onLogin, onClose }: { result: Result; onLogin: () => void; onClose: () => void }) {
  return (
    <AuthCard compactBrand>
      <StepHeader title={TITLE} onBack={onClose} />
      <InvitationResult result={result} onLogin={onLogin} onClose={onClose} />
    </AuthCard>
  )
}

interface InvitationCodeProps {
  value: string
  onChange: (value: string) => void
  error?: string
  autoFocus?: boolean
}

/** Kod alanı ve başlığı. */
function InvitationCode(props: InvitationCodeProps) {
  return (
    <div>
      <span className="field-title" aria-hidden>
        Davet kodu
      </span>
      <CodeField name="code" label="Davet kodu" {...props} />
    </div>
  )
}
