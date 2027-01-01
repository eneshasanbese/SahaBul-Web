import { CircleParking, ShowerHead } from 'lucide-react'
import { useRef, useState, type FormEvent } from 'react'
import type { AppError } from '../../api/errors'
import type { MyPitch, PitchInfo } from '../../api/myPitches'
import { Button } from '../../components/Button'
import { SegmentedPicker, SelectField, TextAreaField, TextField } from '../../components/fields'
import { LeaveGuard } from '../../components/LeaveGuard'
import { RowCard, SwitchRow } from '../../components/RowCard'
import { pitchTypeText, playersText } from '../../format/formats'
import { pitchRules } from '../../forms/pitchRules'
import { useForm } from '../../forms/useForm'

const pitchTypes = [
  { value: 'covered' as const, label: pitchTypeText(true) },
  { value: 'open' as const, label: pitchTypeText(false) },
]
const playerOptions = [5, 6, 7, 8, 9, 10, 11].map((count) => ({ value: String(count), label: playersText(count) }))

interface Values {
  name: string
  description: string
  covered: boolean
  playersPerSide: string
  hasShower: boolean
  hasParking: boolean
}

const emptyValues: Values = {
  name: '',
  description: '',
  covered: true,
  playersPerSide: '',
  hasShower: false,
  hasParking: false,
}

interface Props {
  /** Backend'deki son hâli; yeni sahada `null`. */
  saved: MyPitch | null
  submitLabel: string
  /** Kaydetmeden çıkılırsa neyin silineceği. */
  leaveText: string
  request: (info: PitchInfo) => Promise<MyPitch>
  onSaved: (pitch: MyPitch) => void
  onError?: (error: AppError) => boolean
}

/** Saha bilgilerinin formu (FR-15). */
export function PitchForm({ saved, submitLabel, leaveText, request, onSaved, onError }: Props) {
  const [values, setValues] = useState(() => valuesOf(saved))
  const [base, setBase] = useState(saved)
  const { formRef, errors, busy, send, clearErrors } = useForm()
  const leaving = useRef(false)

  // Sayfa arkada yenilenince, kişi bir şey değiştirmediyse form yeni bilgileri gösterir
  if (saved !== base) {
    setBase(saved)
    if (isSame(values, valuesOf(base))) setValues(valuesOf(saved))
  }

  const change = (changes: Partial<Values>) => {
    setValues((current) => ({ ...current, ...changes }))
    clearErrors(...Object.keys(changes))
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    void send({
      checks: {
        name: pitchRules.name(values.name),
        playersPerSide: pitchRules.playersPerSide(values.playersPerSide),
      },
      request: () =>
        request({
          ...values,
          name: values.name.trim(),
          description: values.description.trim() || null,
          playersPerSide: Number(values.playersPerSide),
        }),
      onSuccess: (pitch) => {
        // Yeni saha eklenince başka sayfa açılır
        leaving.current = saved === null
        onSaved(pitch)
      },
      onError,
    })
  }

  return (
    <>
      <form ref={formRef} className="card pitch-edit-form" onSubmit={submit} noValidate data-testid="pitch-form">
        <TextField
          name="name"
          label="Saha adı"
          placeholder="Örn. A Sahası"
          autoComplete="off"
          value={values.name}
          onChange={(name) => change({ name })}
          error={errors.name}
        />
        <TextAreaField
          name="description"
          label="Açıklama (isteğe bağlı)"
          placeholder="Zemin, aydınlatma, soyunma odası…"
          maxLength={1000}
          value={values.description}
          onChange={(description) => change({ description })}
          error={errors.description}
        />
        <div className="field">
          <span className="field-title">Saha türü</span>
          <SegmentedPicker
            name="pitchType"
            label="Saha türü"
            options={pitchTypes}
            value={values.covered ? 'covered' : 'open'}
            onChange={(type) => change({ covered: type === 'covered' })}
          />
        </div>
        <SelectField
          name="playersPerSide"
          label="Kaça kaç"
          options={playerOptions}
          value={values.playersPerSide}
          onChange={(playersPerSide) => change({ playersPerSide })}
          error={errors.playersPerSide}
        />
        <RowCard>
          <SwitchRow
            icon={ShowerHead}
            name="hasShower"
            label="Duş var"
            checked={values.hasShower}
            onChange={(hasShower) => change({ hasShower })}
          />
          <SwitchRow
            icon={CircleParking}
            name="hasParking"
            label="Otopark var"
            checked={values.hasParking}
            onChange={(hasParking) => change({ hasParking })}
          />
        </RowCard>
        <Button type="submit" busy={busy} data-testid="submit">
          {submitLabel}
        </Button>
      </form>
      <LeaveGuard dirty={!isSame(values, valuesOf(saved))} busy={busy} text={leaveText} leaving={leaving} />
    </>
  )
}

function valuesOf(pitch: MyPitch | null): Values {
  if (pitch === null) return emptyValues
  const { name, description, covered, playersPerSide, hasShower, hasParking } = pitch
  return {
    name,
    description: description ?? '',
    covered,
    playersPerSide: String(playersPerSide),
    hasShower,
    hasParking,
  }
}

/** Kenardaki boşluk kaydedilmediği için değişiklik sayılmaz. */
function isSame(first: Values, second: Values): boolean {
  return (
    first.name.trim() === second.name.trim() &&
    first.description.trim() === second.description.trim() &&
    first.covered === second.covered &&
    first.playersPerSide === second.playersPerSide &&
    first.hasShower === second.hasShower &&
    first.hasParking === second.hasParking
  )
}
