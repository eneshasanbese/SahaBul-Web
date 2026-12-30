import { ChevronLeft } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router'
import { register, verifyRegistration, type Registration } from '../../api/auth'
import type { ApiError } from '../../api/errors'
import { Button } from '../../components/Button'
import { CodeField, PasswordField, PhoneField, SegmentedPicker, TextField } from '../../components/fields'
import { fieldRules } from '../../forms/fieldRules'
import { useCountdown } from '../../forms/useCountdown'
import { useForm } from '../../forms/useForm'
import { paths, withReturnTo } from '../../routing/pages'
import { useSession } from '../../session/SessionProvider'
import { AuthCard } from './AuthCard'

const roles = [
  { value: 'PLAYER' as const, label: 'Oyuncu' },
  { value: 'OWNER' as const, label: 'İşletme sahibi' },
]

const codeStrip = (error: ApiError) => (error.code === 'EMAIL_NOT_SENT' ? 'Kod gönderilemedi.' : undefined)

/**
 * Ekran 2: Kayıt. 1. adımda bilgiler, 2. adımda e-postadaki kod.
 *
 * Adım tarayıcı geçmişinde tutulur; tarayıcının geri düğmesi de 1. adımı dolu alanlarla açar.
 */
export function RegisterPage() {
  const [role, setRole] = useState<(typeof roles)[number]['value']>('PLAYER')
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [code, setCode] = useState('')
  /** Son gönderilen bilgiler; kod bunlarla doğrulanır. Sayfa yenilenince silinir ve 1. adım açılır. */
  const [sent, setSent] = useState<Registration | null>(null)
  const countdown = useCountdown()
  const navigate = useNavigate()
  const location = useLocation()
  const [search] = useSearchParams()
  const { start } = useSession()
  const { formRef, errors, busy, send, clearErrors } = useForm()
  const verifying = sent !== null && location.state?.step === 2

  const sendDetails = (event: FormEvent) => {
    event.preventDefault()
    const registration = { role, fullName: fullName.trim(), email: email.trim(), phone: `+90${phone}`, password }
    void send({
      checks: {
        fullName: fieldRules.name(fullName),
        email: fieldRules.email(email),
        phone: fieldRules.phone(registration.phone),
        password: fieldRules.newPassword(password),
      },
      request: () => register(registration),
      onSuccess: ({ resendAfterSeconds }) => {
        setSent(registration)
        setCode('')
        countdown.start(resendAfterSeconds)
        navigate(location.pathname + location.search, { state: { ...location.state, step: 2 } })
      },
      stripText: codeStrip,
    })
  }

  const requestNewCode = (registration: Registration) => {
    setCode('')
    void send({
      request: () => register(registration),
      onSuccess: ({ resendAfterSeconds }) => countdown.start(resendAfterSeconds),
      onFieldErrors: () => navigate(-1),
      stripText: codeStrip,
      onRetry: () => requestNewCode(registration),
    })
  }

  const verify = (event: FormEvent, registration: Registration) => {
    event.preventDefault()
    void send({
      checks: { code: fieldRules.code(code) },
      request: () => verifyRegistration(registration.email, code, registration.password),
      onSuccess: (session) => start(session.token, session.account),
      fieldErrorsOf: (error) =>
        error.code === 'INVALID_CODE' ? { code: 'Kod yanlış veya süresi dolmuş.' } : undefined,
      // Numara bu arada başka hesapta doğrulandıysa bilgilere dönülür
      onFieldErrors: (fieldErrors) => {
        if (fieldErrors.code === undefined) navigate(-1)
      },
    })
  }

  if (verifying) {
    return (
      <AuthCard compactBrand>
        <form
          ref={formRef}
          className="auth-form"
          onSubmit={(event) => verify(event, sent)}
          noValidate
          data-testid="verify-form"
        >
          <StepHeader title="E-postanı doğrula" step={2} onBack={() => navigate(-1)} disabled={busy} />
          <p className="auth-text">
            6 haneli kodu <strong>{sent.email}</strong> adresine gönderdik.
          </p>
          <CodeField
            name="code"
            label="Kod"
            value={code}
            onChange={(value) => {
              setCode(value)
              clearErrors('code')
            }}
            error={errors.code}
          />
          <p className="auth-note">Kod 10 dakika geçerlidir. Gelmediyse spam klasörüne bak.</p>
          <p className="auth-centered">
            <button
              type="button"
              className="auth-link-button"
              disabled={busy || countdown.seconds > 0}
              onClick={() => requestNewCode(sent)}
              data-testid="new-code"
            >
              {countdown.seconds > 0 ? `Yeni kod iste (${countdown.label})` : 'Yeni kod iste'}
            </button>
          </p>
          <Button type="submit" busy={busy} data-testid="submit">
            Doğrula
          </Button>
        </form>
      </AuthCard>
    )
  }

  return (
    <AuthCard compactBrand>
      <form ref={formRef} className="auth-form" onSubmit={sendDetails} noValidate data-testid="register-form">
        <StepHeader
          title="Kayıt ol"
          step={1}
          onBack={() =>
            navigate(withReturnTo(paths.login, search.get('returnTo')), { state: { goBack: location.state?.goBack } })
          }
          disabled={busy}
        />
        <SegmentedPicker name="role" label="Hesap türü" options={roles} value={role} onChange={setRole} />
        <TextField
          name="fullName"
          label="Ad soyad"
          autoComplete="name"
          value={fullName}
          onChange={(value) => {
            setFullName(value)
            clearErrors('fullName')
          }}
          error={errors.fullName}
        />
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
        <PasswordField
          name="password"
          label="Parola"
          autoComplete="new-password"
          helper="En az 8 karakter, bir harf ve bir rakam"
          value={password}
          onChange={(value) => {
            setPassword(value)
            clearErrors('password')
          }}
          error={errors.password}
        />
        {role === 'OWNER' && (
          <p className="info-box">İşletme bilgilerini kayıttan sonra başvuru formunda yazarsın.</p>
        )}
        <Button type="submit" busy={busy} data-testid="submit">
          Devam et
        </Button>
      </form>
    </AuthCard>
  )
}

interface StepHeaderProps {
  title: string
  step: 1 | 2
  onBack: () => void
  /** İstek sürerken geri dönülmez. */
  disabled: boolean
}

function StepHeader({ title, step, onBack, disabled }: StepHeaderProps) {
  return (
    <>
      <div className="auth-step-header">
        <button
          type="button"
          className="auth-back"
          onClick={onBack}
          disabled={disabled}
          aria-label="Geri"
          data-testid="back"
        >
          <ChevronLeft size={22} aria-hidden />
        </button>
        <h1 className="auth-title">{title}</h1>
        <span className="auth-step-count">{step}/2</span>
      </div>
      <div className="auth-steps" aria-hidden>
        <span className="auth-step-done" />
        <span className={step === 2 ? 'auth-step-done' : undefined} />
      </div>
    </>
  )
}
