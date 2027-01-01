import { useState, type FormEvent } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router'
import { login } from '../../api/auth'
import type { ApiError } from '../../api/errors'
import { Button, ButtonLink } from '../../components/Button'
import { PasswordField, TextField } from '../../components/fields'
import { fieldRules } from '../../forms/fieldRules'
import { useForm } from '../../forms/useForm'
import { paths, withReturnTo } from '../../routing/pages'
import { invitedEmail } from '../../session/pendingInvitation'
import { useSession } from '../../session/SessionProvider'
import { AuthCard } from './AuthCard'

/** Girişi engelleyen nedenler (docs/05, Ekran 1). */
const blockedTexts: Record<string, string> = {
  INVALID_CREDENTIALS: 'E-posta veya parola yanlış.',
  ACCOUNT_LOCKED: 'Çok fazla yanlış deneme yapıldı. 15 dakika sonra yeniden dene.',
  ACCOUNT_UNVERIFIED: 'Kaydın tamamlanmadı. Aynı e-postayla yeniden kayıt ol.',
  ACCOUNT_PASSIVE: 'Hesabın kapalı. Aynı e-postayla yeniden kayıt ol veya yeni bir davet kabul et.',
  ACCOUNT_SUSPENDED: 'Hesabın askıya alındı.',
}

/** İki alan birden kırmızı olur, yazı yalnız parolanın altında durur. */
function blockedErrors(error: ApiError) {
  const text = blockedTexts[error.code]
  return text === undefined ? undefined : { email: '', password: text }
}

/** Ekran 1: Giriş. Girişten sonra açılacak sayfayı PageGate seçer. */
export function LoginPage() {
  const [email, setEmail] = useState(invitedEmail)
  const [password, setPassword] = useState('')
  const [search] = useSearchParams()
  const { state } = useLocation()
  const { start } = useSession()
  const { formRef, errors, busy, send, clearErrors } = useForm()

  const submit = (event: FormEvent) => {
    event.preventDefault()
    void send({
      checks: { email: fieldRules.email(email), password: fieldRules.password(password) },
      request: () => login(email.trim(), password),
      onSuccess: (session) => start(session.token, session.account),
      fieldErrorsOf: blockedErrors,
    })
  }

  // Ortak hata iki alandan birden kalkar
  const fieldChanged = (field: string) =>
    errors.email === '' ? clearErrors('email', 'password') : clearErrors(field)

  return (
    <AuthCard>
      <form ref={formRef} className="auth-form" onSubmit={submit} noValidate data-testid="login-form">
        <h1 className="auth-title">Giriş yap</h1>
        <TextField
          name="email"
          label="E-posta"
          type="email"
          autoComplete="username"
          value={email}
          onChange={(value) => {
            setEmail(value)
            fieldChanged('email')
          }}
          error={errors.email}
        />
        <PasswordField
          name="password"
          label="Parola"
          autoComplete="current-password"
          value={password}
          onChange={(value) => {
            setPassword(value)
            fieldChanged('password')
          }}
          error={errors.password}
        />
        <Link
          to={withReturnTo(paths.passwordReset, search.get('returnTo'))}
          state={{ goBack: state?.goBack }}
          className="auth-small-link"
          data-testid="open-password-reset"
        >
          Parolamı unuttum
        </Link>
        <Button type="submit" busy={busy} data-testid="submit">
          Giriş yap
        </Button>
        <p className="auth-centered">
          Hesabın yok mu?{' '}
          <Link
            to={withReturnTo(paths.register, search.get('returnTo'))}
            state={{ goBack: state?.goBack }}
            data-testid="open-register"
          >
            Kayıt ol
          </Link>
        </p>
        <div className="auth-pair">
          <ButtonLink variant="secondary" to={paths.invitation} data-testid="open-invitation">
            Davet kodum var
          </ButtonLink>
          <ButtonLink variant="secondary" to={paths.pitches}>
            Sahalara göz at
          </ButtonLink>
        </div>
      </form>
    </AuthCard>
  )
}
