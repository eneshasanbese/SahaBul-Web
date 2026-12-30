import { useEffect, useRef, useState, type FormEvent } from 'react'
import type { FreeSlot, PhoneBooking } from '../../api/calendar'
import { ApiError, dialogErrorText } from '../../api/errors'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { PhoneField, TextField } from '../../components/fields'
import { slotTime } from '../../format/formats'
import { fieldRules } from '../../forms/fieldRules'
import { useForm } from '../../forms/useForm'
import { slotPrice } from './SlotList'

const errorTexts = {
  SLOT_TAKEN: 'Bu saat az önce doldu. Başka bir saat seç.',
  SLOT_NOT_BOOKABLE: 'Bu saat artık seçilemez. Başka bir saat seç.',
  PITCH_NOT_PUBLISHED: 'Yayında olmayan sahaya telefon rezervasyonu girilemez.',
  PRICES_MISSING: 'Fiyatlar girilmeden telefon rezervasyonu girilemez.',
}

interface Props {
  pitchName: string
  slot: FreeSlot
  /** Kaydeder ve pencereyi kapatır. `answerLost`: önceki bir denemenin cevabı gelmedi. */
  onSave: (booking: PhoneBooking, answerLost: boolean) => Promise<void>
  onClose: () => void
}

/** Telefonla arayan müşteri için rezervasyon (FR-30). */
export function PhoneBookingDialog({ pitchName, slot, onSave, onClose }: Props) {
  const [name, setName] = useState('')
  const [phone, setPhone] = useState('')
  const [errorText, setErrorText] = useState<string | null>(null)
  const answerLost = useRef(false)
  const nameField = useRef<HTMLInputElement>(null)
  const { formRef, errors, busy, send, clearErrors } = useForm()

  useEffect(() => nameField.current?.focus(), [])

  const save = (event: FormEvent) => {
    event.preventDefault()
    if (busy) return
    setErrorText(null)
    const customerName = name.trim()
    const customerPhone = `+90${phone}`
    void send({
      checks: { customerName: fieldRules.customerName(customerName), customerPhone: fieldRules.phone(customerPhone) },
      request: () => onSave({ startsAt: slot.startsAt, customerName, customerPhone }, answerLost.current),
      onSuccess: () => {},
      onError: (error) => {
        if (!(error instanceof ApiError)) answerLost.current = true
        else if (Object.keys(error.fieldErrors).length > 0) return false
        setErrorText(dialogErrorText(error, errorTexts))
        return true
      },
    })
  }

  return (
    <Dialog title="Telefon rezervasyonu" onClose={() => !busy && onClose()} testId="phone-booking-dialog">
      <p className="dialog-note">
        {pitchName}, {slotTime(slot.startsAt)}
      </p>
      <form ref={formRef} className="calendar-form" onSubmit={save} noValidate>
        <TextField
          name="customerName"
          label="Müşterinin adı soyadı"
          autoComplete="off"
          ref={nameField}
          value={name}
          onChange={(value) => {
            setName(value)
            clearErrors('customerName')
          }}
          error={errors.customerName}
        />
        <PhoneField
          name="customerPhone"
          label="Müşterinin telefonu"
          autoComplete="off"
          value={phone}
          onChange={(value) => {
            setPhone(value)
            clearErrors('customerPhone')
          }}
          error={errors.customerPhone}
        />
        <p className="info-box">
          Tutar <strong>{slotPrice(slot.price)}</strong>, tesiste ödenir. Rezervasyon bu fiyatla kaydedilir.
        </p>
        <DialogError text={errorText} />
        <Button type="submit" busy={busy} data-testid="submit">
          Rezervasyonu kaydet
        </Button>
      </form>
    </Dialog>
  )
}
