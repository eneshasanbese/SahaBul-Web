import { Check } from 'lucide-react'
import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { changeName, changePassword, changePhone } from '../../api/account'
import { ApiError, dialogErrorText } from '../../api/errors'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { PasswordField, PhoneField, TextField } from '../../components/fields'
import { fieldRules } from '../../forms/fieldRules'
import { useForm, type FieldErrors } from '../../forms/useForm'
import type { SessionUser } from '../../session/user'
import type { Theme } from '../../styles/theme'

interface FormDialogProps {
  title: string
  submitLabel: string
  /** Alan adı → hata yazısı veya `null`. */
  checks: Record<string, string | null>
  /** Kaydeder; başarılı olunca pencere kapanır. */
  onSave: () => Promise<void>
  onClose: () => void
  children: (errors: FieldErrors, clearErrors: (...fields: string[]) => void) => ReactNode
}

/** Hesabım'daki form pencerelerinin ortak kısmı. İstek sürerken kapanmaz. */
function FormDialog({ title, submitLabel, checks, onSave, onClose, children }: FormDialogProps) {
  const [errorText, setErrorText] = useState<string | null>(null)
  const { formRef, errors, busy, send, clearErrors } = useForm()

  // Pencere ilk alanı seçili açılır
  useEffect(() => formRef.current?.querySelector('input')?.focus(), [])

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setErrorText(null)
    void send({
      checks,
      request: onSave,
      onSuccess: onClose,
      onError: (error) => {
        if (error instanceof ApiError && Object.keys(error.fieldErrors).length > 0) return false
        setErrorText(dialogErrorText(error))
        return true
      },
    })
  }

  return (
    <Dialog title={title} onClose={() => !busy && onClose()} testId="account-dialog">
      <form ref={formRef} className="dialog-form" onSubmit={submit} noValidate>
        {children(errors, clearErrors)}
        <DialogError text={errorText} />
        <Button type="submit" busy={busy} data-testid="submit">
          {submitLabel}
        </Button>
      </form>
    </Dialog>
  )
}

interface ChangeProps {
  user: SessionUser
  onChanged: (user: SessionUser) => void
  onClose: () => void
}

export function NameDialog({ user, onChanged, onClose }: ChangeProps) {
  const [fullName, setFullName] = useState(user.fullName)
  return (
    <FormDialog
      title="Adı değiştir"
      submitLabel="Kaydet"
      checks={{ fullName: fieldRules.name(fullName) }}
      onSave={async () => onChanged(await changeName(fullName.trim()))}
      onClose={onClose}
    >
      {(errors, clearErrors) => (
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
      )}
    </FormDialog>
  )
}

export function PhoneDialog({ user, onChanged, onClose }: ChangeProps) {
  const [digits, setDigits] = useState(user.phone?.slice('+90'.length) ?? '')
  const phone = `+90${digits}`
  return (
    <FormDialog
      title="Telefonu değiştir"
      submitLabel="Kaydet"
      checks={{ phone: fieldRules.phone(phone) }}
      onSave={async () => onChanged(await changePhone(phone))}
      onClose={onClose}
    >
      {(errors, clearErrors) => (
        <PhoneField
          name="phone"
          label="Telefon"
          value={digits}
          onChange={(value) => {
            setDigits(value)
            clearErrors('phone')
          }}
          error={errors.phone}
        />
      )}
    </FormDialog>
  )
}

export function PasswordDialog({ onClose }: { onClose: () => void }) {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  return (
    <FormDialog
      title="Parolayı değiştir"
      submitLabel="Parolayı değiştir"
      checks={{
        currentPassword: current === '' ? 'Mevcut parolanı yaz.' : null,
        newPassword: fieldRules.newPassword(next),
      }}
      onSave={() => changePassword(current, next)}
      onClose={onClose}
    >
      {(errors, clearErrors) => (
        <>
          <PasswordField
            name="currentPassword"
            label="Mevcut parola"
            autoComplete="current-password"
            value={current}
            onChange={(value) => {
              setCurrent(value)
              clearErrors('currentPassword')
            }}
            error={errors.currentPassword}
          />
          <PasswordField
            name="newPassword"
            label="Yeni parola"
            autoComplete="new-password"
            helper="En az 8 karakter, bir harf ve bir rakam"
            value={next}
            onChange={(value) => {
              setNext(value)
              clearErrors('newPassword')
            }}
            error={errors.newPassword}
          />
        </>
      )}
    </FormDialog>
  )
}

export const themeTexts: Record<Theme, string> = {
  system: 'Cihaz ayarına uy',
  light: 'Açık',
  dark: 'Karanlık',
}

interface ThemeDialogProps {
  theme: Theme
  onSelect: (theme: Theme) => void
  onClose: () => void
}

/** Seçilen tema hemen uygulanır; düğme yoktur. */
export function ThemeDialog({ theme, onSelect, onClose }: ThemeDialogProps) {
  return (
    <Dialog title="Tema" onClose={onClose} testId="theme-dialog">
      <div className="theme-options">
        {(Object.keys(themeTexts) as Theme[]).map((option) => (
          <button
            key={option}
            type="button"
            className="row"
            onClick={() => onSelect(option)}
            aria-pressed={option === theme}
            data-testid={`theme-${option}`}
          >
            <span>{themeTexts[option]}</span>
            {option === theme && <Check size={18} aria-hidden />}
          </button>
        ))}
      </div>
    </Dialog>
  )
}
