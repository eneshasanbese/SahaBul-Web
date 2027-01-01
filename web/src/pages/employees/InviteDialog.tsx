import { Plus, X } from 'lucide-react'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { ApiError, dialogErrorText } from '../../api/errors'
import { invite, loadStaff, type NewInvitation, type Staff } from '../../api/staff'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { DigitField, TextField } from '../../components/fields'
import { fieldRules } from '../../forms/fieldRules'
import { useForm } from '../../forms/useForm'

const MAX_PEOPLE = 10

interface Person {
  key: number
  fullName: string
  email: string
}

interface Props {
  staff: Staff
  onInvited: (staff: Staff) => void
  onClose: () => void
}

/** Bir veya daha çok kişiyi davet etme (FR-13). İstek sürerken kapanmaz. */
export function InviteDialog({ staff, onInvited, onClose }: Props) {
  const [wantedCount, setWantedCount] = useState('')
  const [people, setPeople] = useState<Person[]>([{ key: 0, fullName: '', email: '' }])
  const nextKey = useRef(1)
  const [errorText, setErrorText] = useState<string | null>(null)
  /** Önceki denemenin cevabı gelmedi; davet kaydedilmiş olabilir. */
  const mayBeSent = useRef(false)
  const [knownIds] = useState(() => staff.invitations.map(({ id }) => id))
  const { formRef, errors, busy, send, clearErrors } = useForm()

  useEffect(() => formRef.current?.querySelector('input')?.focus(), [])

  const change = (index: number, field: 'fullName' | 'email', value: string) => {
    setPeople(people.map((person, at) => (at === index ? { ...person, [field]: value } : person)))
    clearErrors(`people[${index}].${field}`)
  }

  const add = () => {
    setPeople([...people, { key: nextKey.current++, fullName: '', email: '' }])
    // "Kişi sayısından fazla olamaz" hatası artık geçerli olmayabilir
    clearErrors('wantedCount')
  }

  const remove = (index: number) => {
    setPeople(people.filter((_, at) => at !== index))
    // Sonraki kişilerin sırası değiştiği için hataları başka satırda görünürdü
    clearErrors('wantedCount', ...people.flatMap((_, at) => [`people[${at}].fullName`, `people[${at}].email`]))
  }

  const request = async (invitation: NewInvitation): Promise<Staff> => {
    if (mayBeSent.current) {
      const latest = await loadStaff()
      if (latest.invitations.some((saved) => !knownIds.includes(saved.id) && isSame(saved, invitation))) return latest
      mayBeSent.current = false
    }
    try {
      return await invite(invitation)
    } catch (error) {
      if (!(error instanceof ApiError)) mayBeSent.current = true
      throw error
    }
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setErrorText(null)
    const invitation = {
      wantedCount: Number(wantedCount),
      people: people.map(({ fullName, email }) => ({
        fullName: fullName.trim(),
        email: email.trim(),
      })),
    }
    void send({
      checks: checksOf(invitation),
      request: () => request(invitation),
      onSuccess: onInvited,
      onError: (error) => {
        if (error instanceof ApiError && Object.keys(error.fieldErrors).length > 0) return false
        setErrorText(
          dialogErrorText(error, {
            INVITATION_NOT_SENT: 'Davet gönderilemedi. Yeniden dene.',
          }),
        )
        return true
      },
    })
  }

  return (
    <Dialog title="Çalışan davet et" onClose={() => !busy && onClose()} testId="invite-dialog">
      <p className="dialog-note">
        Her kişiye 6 haneli kod gider; davet 7 gün geçerlidir. İlk kabul edenler, aradığın sayı dolana kadar çalışan
        olur.
      </p>
      <form ref={formRef} className="dialog-form" onSubmit={submit} noValidate>
        <DigitField
          name="wantedCount"
          label="Kaç çalışan arıyorsun?"
          digits={2}
          value={wantedCount}
          onChange={(value) => {
            setWantedCount(value)
            clearErrors('wantedCount')
          }}
          error={errors.wantedCount}
        />
        {people.map(({ key, fullName, email }, index) => (
          <fieldset key={key} className="card invite-person" data-testid={`person-${index}`}>
            <div className="invite-person-header">
              <strong>{index + 1}. kişi</strong>
              {people.length > 1 && (
                <button
                  type="button"
                  className="icon-button"
                  onClick={() => remove(index)}
                  disabled={busy}
                  aria-label={`${index + 1}. kişiyi sil`}
                  data-testid={`remove-person-${index}`}
                >
                  <X size={18} aria-hidden />
                </button>
              )}
            </div>
            <TextField
              name={`people[${index}].fullName`}
              label="Ad soyad"
              autoComplete="off"
              value={fullName}
              onChange={(value) => change(index, 'fullName', value)}
              error={errors[`people[${index}].fullName`]}
            />
            <TextField
              name={`people[${index}].email`}
              label="E-posta"
              type="email"
              autoComplete="off"
              placeholder="ad@ornek.com"
              value={email}
              onChange={(value) => change(index, 'email', value)}
              error={errors[`people[${index}].email`]}
            />
          </fieldset>
        ))}
        {people.length < MAX_PEOPLE && (
          <button
            type="button"
            className="link-button invite-add"
            onClick={add}
            disabled={busy}
            data-testid="add-person"
          >
            <Plus size={18} aria-hidden />
            Kişi ekle
          </button>
        )}
        <DialogError text={errorText} />
        <Button type="submit" busy={busy} data-testid="send-invitation">
          Daveti gönder
        </Button>
      </form>
    </Dialog>
  )
}

/** Alan adları backend'in `fieldErrors`'ındakilerle aynıdır. */
function checksOf({ wantedCount, people }: NewInvitation): Record<string, string | null> {
  const checks: Record<string, string | null> = { wantedCount: null }
  if (wantedCount === 0) checks.wantedCount = 'Kaç çalışan aradığını yaz.'
  else if (wantedCount > people.length) {
    checks.wantedCount = 'Aradığın sayı, davet ettiğin kişi sayısından fazla olamaz.'
  }
  const emails = people.map(({ email }) => email.toLowerCase())
  people.forEach(({ fullName, email }, index) => {
    const repeated = emails.indexOf(emails[index]!) < index
    checks[`people[${index}].fullName`] = fieldRules.name(fullName)
    checks[`people[${index}].email`] = fieldRules.email(email) ?? (repeated ? 'Bu e-posta listede iki kez var.' : null)
  })
  return checks
}

/** Kaydedilen davet, gönderilmek istenenle aynı mı? */
function isSame(saved: Staff['invitations'][number], sent: NewInvitation): boolean {
  const emailsOf = (people: { email: string }[]) =>
    people
      .map(({ email }) => email.toLowerCase())
      .sort()
      .join(' ')
  return saved.wantedCount === sent.wantedCount && emailsOf(saved.recipients) === emailsOf(sent.people)
}
