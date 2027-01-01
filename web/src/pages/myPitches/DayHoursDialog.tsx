import { useState } from 'react'
import type { DayHours } from '../../api/myPitches'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { CheckField, FieldPair, SelectField } from '../../components/fields'
import { SwitchRow } from '../../components/RowCard'
import { hourText } from '../../format/formats'
import { closingText, dayName } from '../../format/weekText'

const hourOptions = Array.from({ length: 24 }, (_, hour) => ({ value: String(hour), label: hourText(hour) }))

interface Props {
  dayOfWeek: number
  /** Saati girilmemiş günde `undefined`. */
  hours: DayHours | undefined
  onApply: (hours: DayHours, everyDay: boolean) => void
  onClose: () => void
}

/** Bir günün saatleri seçilir; yalnız listeyi değiştirir, kaydetmez. */
export function DayHoursDialog({ dayOfWeek, hours, onApply, onClose }: Props) {
  const [isOpen, setIsOpen] = useState(hours?.openHour !== null)
  const [openHour, setOpenHour] = useState(String(hours?.openHour ?? ''))
  const [closeHour, setCloseHour] = useState(String(hours?.closeHour ?? ''))
  const [everyDay, setEveryDay] = useState(false)
  const [checked, setChecked] = useState(false)
  const complete = openHour !== '' && closeHour !== ''
  const hasError = checked && isOpen && !complete

  const apply = () => {
    setChecked(true)
    if (!isOpen) onApply({ openHour: null, closeHour: null }, everyDay)
    else if (complete) onApply({ openHour: Number(openHour), closeHour: Number(closeHour) }, everyDay)
  }

  return (
    <Dialog title={dayName(dayOfWeek)} onClose={onClose} testId="day-dialog">
      <div className="day-hours">
        <SwitchRow
          name="isOpen"
          label="Bu gün açık"
          checked={isOpen}
          onChange={(value) => {
            setIsOpen(value)
            setChecked(false)
          }}
        />
        <FieldPair
          name="hours"
          helper={isOpen && complete ? closingText(dayOfWeek, Number(openHour), Number(closeHour)) : undefined}
          error={hasError ? 'Açılış ve kapanış saatini seç.' : undefined}
        >
          <SelectField
            name="openHour"
            label="Açılış"
            options={hourOptions}
            value={openHour}
            onChange={setOpenHour}
            disabled={!isOpen}
            error={hasError && openHour === '' ? '' : undefined}
          />
          <SelectField
            name="closeHour"
            label="Kapanış"
            options={hourOptions}
            value={closeHour}
            onChange={setCloseHour}
            disabled={!isOpen}
            error={hasError && closeHour === '' ? '' : undefined}
          />
        </FieldPair>
        <CheckField name="everyDay" label="Bütün günlere uygula" checked={everyDay} onChange={setEveryDay} />
        <Button onClick={apply} data-testid="apply-hours">
          Tamam
        </Button>
      </div>
    </Dialog>
  )
}
