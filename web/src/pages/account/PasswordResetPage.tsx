import { useState, type FormEvent } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router'
import { confirmPasswordReset, requestPasswordReset, verifyPasswordReset } from '../../api/auth'
import type { ApiError } from '../../api/errors'
import { Button } from '../../components/Button'
import { CodeField, PasswordField, TextField } from '../../components/fields'
import { useStrip } from '../../components/StripProvider'
import { fieldRules } from '../../forms/fieldRules'
import { useCountdown } from '../../forms/useCountdown'
import { useForm } from '../../forms/useForm'
import { paths, withReturnTo } from '../../routing/pages'
import { AuthCard } from './AuthCard'
import { NewCodeButton } from './NewCodeButton'
import { StepHeader } from './StepHeader'

/** Cevap süre taşımaz; backend yeni kodu bu kadar saniyede bir gönderir. */
const RESEND_AFTER_SECONDS = 60

const codeErrors = (error: ApiError) =>
  error.code === 'INVALID_CODE' ? { code: 'Kod yanlış veya süresi dolmuş.' } : undefined

/**
 * Ekran 3: Parola sıfırlama (FR-05). Sırayla e-posta, e-postadaki kod ve yeni parola.
 *
 * Adım, Kayıt'taki gibi tarayıcı geçmişinde tutulur.
 */
export function PasswordResetPage() {
  const [email, setEmail] = useState('')
  const [code, setCode] = useState('')
  const [password, setPassword] = useState('')
  /** Kodun istendiği e-posta. Sayfa yenilenince silinir ve 1. adım açılır. */
  const [sentEmail, setSentEmail] = useState<string | null>(null)
  /** Backend'in doğru bulduğu kod; parola değiştirilirken yeniden gönderilir. */
  const [verifiedCode, setVerifiedCode] = useState<string | null>(null)
  const countdown = useCountdown()
  const navigate = useNavigate()
  const location = useLocation()
  const [search] = useSearchParams()
  const { showInfo } = useStrip()
  const { formRef, errors, busy, send, clearErrors } = useForm()

  const openStep = (step: 2 | 3) =>
    navigate(location.pathname + location.search, { state: { ...location.state, step } })

  const openLogin = (replace: boolean) =>
    navigate(withReturnTo(paths.login, search.get('returnTo')), {
      replace,
      state: { goBack: location.state?.goBack },
    })

  const requestCode = (event: FormEvent) => {
    event.preventDefault()
    const address = email.trim()
    void send({
      checks: { email: fieldRules.email(email) },
      request: () => requestPasswordReset(address),
      onSuccess: () => {
        // Süre dolmadan aynı e-postaya yeni kod gitmez; eldeki kod geçerli kalır ve sayım sürer
        if (address !== sentEmail || countdown.seconds === 0) countdown.start(RESEND_AFTER_SECONDS)
        setSentEmail(address)
        setCode('')
        setVerifiedCode(null)
        openStep(2)
      },
    })
  }

  const requestNewCode = (address: string) => {
    setCode('')
    void send({
      request: () => requestPasswordReset(address),
      onSuccess: () => countdown.start(RESEND_AFTER_SECONDS),
      onRetry: () => requestNewCode(address),
    })
  }

  const verify = (event: FormEvent, address: string) => {
    event.preventDefault()
    void send({
      checks: { code: fieldRules.code(code) },
      request: () => verifyPasswordReset(address, code),
      onSuccess: () => {
        setVerifiedCode(code)
        openStep(3)
      },
      fieldErrorsOf: codeErrors,
    })
  }

  const confirm = (event: FormEvent, address: string, validCode: string) => {
    event.preventDefault()
    void send({
      checks: { password: fieldRules.newPassword(password) },
      request: () => confirmPasswordReset(address, validCode, password),
      onSuccess: () => {
        openLogin(true)
        showInfo('Parolan değişti. Yeni parolanla giriş yap.')
      },
      fieldErrorsOf: codeErrors,
      // Kodun süresi bu arada dolduysa kod adımına dönülür
      onFieldErrors: (fieldErrors) => {
        if (fieldErrors.code !== undefined) navigate(-1)
      },
    })
  }

  const step: unknown = location.state?.step
  if (sentEmail !== null && verifiedCode !== null && step === 3) {
    return (
      <AuthCard compactBrand>
        <form
          key="password"
          ref={formRef}
          className="auth-form"
          onSubmit={(event) => confirm(event, sentEmail, verifiedCode)}
          noValidate
          data-testid="new-password-form"
        >
          <StepHeader title="Yeni parola belirle" step={3} steps={3} onBack={() => navigate(-1)} disabled={busy} />
          <p className="auth-text">Kod doğrulandı. Şimdi yeni parolanı yaz.</p>
          <PasswordField
            name="password"
            label="Yeni parola"
            autoComplete="new-password"
            helper="En az 8 karakter, bir harf ve bir rakam"
            value={password}
            onChange={(value) => {
              setPassword(value)
              clearErrors('password')
            }}
            error={errors.password}
          />
          <p className="auth-note">Parolan değişince açık oturumların hepsi kapanır.</p>
          <Button type="submit" busy={busy} data-testid="submit">
            Parolayı değiştir
          </Button>
        </form>
      </AuthCard>
    )
  }

  if (sentEmail !== null && (step === 2 || step === 3)) {
    return (
      <AuthCard compactBrand>
        <form
          key="code"
          ref={formRef}
          className="auth-form"
          onSubmit={(event) => verify(event, sentEmail)}
          noValidate
          data-testid="code-form"
        >
          <StepHeader title="Kodu gir" step={2} steps={3} onBack={() => navigate(-1)} disabled={busy} />
          <p className="info-box">Bu e-postayla doğrulanmış bir hesap varsa kod gönderildi.</p>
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
          <NewCodeButton countdown={countdown} busy={busy} onClick={() => requestNewCode(sentEmail)} />
          <Button type="submit" busy={busy} data-testid="submit">
            Kodu doğrula
          </Button>
        </form>
      </AuthCard>
    )
  }

  return (
    <AuthCard compactBrand>
      <form
        key="email"
        ref={formRef}
        className="auth-form"
        onSubmit={requestCode}
        noValidate
        data-testid="reset-form"
      >
        <StepHeader
          title="Parolanı sıfırla"
          step={1}
          steps={3}
          onBack={() => openLogin(false)}
          disabled={busy}
        />
        <p className="auth-text">E-postanı yaz, sana 6 haneli bir kod gönderelim.</p>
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
        <Button type="submit" busy={busy} data-testid="submit">
          Kod gönder
        </Button>
      </form>
    </AuthCard>
  )
}
