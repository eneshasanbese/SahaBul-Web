import { useState, type FormEvent } from 'react'
import type { CalendarDay, FreeSlot } from '../../api/calendar'
import { dialogErrorText } from '../../api/errors'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { DialogError } from '../../components/DialogError'
import { FieldPair, SelectField } from '../../components/fields'
import { dayDate, hourText } from '../../format/formats'
import { turkeyHour } from '../../format/hourOptions'
import { useForm } from '../../forms/useForm'
import { openHours, startOptions } from './dayRules'

interface Props {
  pitchName: string
  day: CalendarDay
  /** Başlangıçta seçili gelen saat. */
  slot: FreeSlot
  /** Saatleri kapatır ve pencereyi kapatır. */
  onSave: (startsAt: string, hourCount: number) => Promise<void>
  onClose: () => void
}

/** Art arda bir veya daha çok saati kapatır (FR-20). */
export function CloseSlotsDialog({ pitchName, day, slot, onSave, onClose }: Props) {
  const [startsAt, setStartsAt] = useState(slot.startsAt)
  const [hourCount, setHourCount] = useState(1)
  const [errorText, setErrorText] = useState<string | null>(null)
  const { formRef, busy, send } = useForm()

  const starts = startOptions(day).map((option) => ({
    value: option.startsAt,
    label: hourText(turkeyHour(option.startsAt)),
  }))
  const ends = Array.from({ length: openHours(day, startsAt) }, (_, index) => ({
    value: String(index + 1),
    label: hourText((turkeyHour(startsAt) + index + 1) % 24),
  }))

  const save = (event: FormEvent) => {
    event.preventDefault()
    if (busy) return
    setErrorText(null)
    void send({
      request: () => onSave(startsAt, hourCount),
      onSuccess: () => {},
      onError: (error) => {
        setErrorText(dialogErrorText(error))
        return true
      },
    })
  }

  return (
    <Dialog title="Saati kapat" onClose={() => !busy && onClose()} testId="close-slots-dialog">
      <p className="dialog-note">
        {pitchName}, {dayDate(day.date)}
      </p>
      <form ref={formRef} className="calendar-form" onSubmit={save}>
        <FieldPair name="hourCount" helper={`${hourCount} saat kapanacak.`}>
          <SelectField
            name="start"
            label="Başlangıç"
            placeholder={null}
            value={startsAt}
            onChange={(value) => {
              setStartsAt(value)
              setHourCount(1)
            }}
            options={starts}
          />
          <SelectField
            name="end"
            label="Bitiş"
            placeholder={null}
            value={String(hourCount)}
            onChange={(value) => setHourCount(Number(value))}
            options={ends}
          />
        </FieldPair>
        <p className="info-box">Oyuncular bu saatleri dolu görür. İstediğin zaman yeniden açabilirsin.</p>
        <DialogError text={errorText} />
        <Button type="submit" busy={busy} data-testid="submit">
          Kapat
        </Button>
      </form>
    </Dialog>
  )
}
