import { TriangleAlert } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { updatePrices, type MyPitch, type PitchPrices } from '../../api/myPitches'
import { Button } from '../../components/Button'
import { FieldPair, PriceField, SelectField } from '../../components/fields'
import { LeaveGuard } from '../../components/LeaveGuard'
import { useStrip } from '../../components/StripProvider'
import { hourText } from '../../format/formats'
import { parsePrice, priceInputText } from '../../format/price'
import { pitchRules, pricePairError } from '../../forms/pitchRules'
import { useForm } from '../../forms/useForm'

const hourOptions = Array.from({ length: 24 }, (_, hour) => ({ value: String(hour), label: hourText(hour) }))

type PriceName = 'weekdayDay' | 'weekdayEvening' | 'weekendDay' | 'weekendEvening'
type Values = Record<keyof PitchPrices, string>

interface Props {
  pitch: MyPitch
  onSaved: (pitch: MyPitch) => void
}

/** Sahanın dört fiyatı ve akşamın başlangıcı; yalnız sahip değiştirir (FR-17). */
export function PricesTab({ pitch, onSaved }: Props) {
  const saved = pitch.prices
  const [values, setValues] = useState(() => valuesOf(saved))
  const [base, setBase] = useState(saved)
  const { formRef, errors, busy, send, clearErrors } = useForm()
  const { showInfo } = useStrip()

  // Sayfa arkada yenilenince, kişi bir şey değiştirmediyse form yeni fiyatları gösterir
  if (saved !== base) {
    setBase(saved)
    if (!differs(values, base)) setValues(valuesOf(saved))
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    void send({
      checks: {
        weekdayDay: pitchRules.dayPrice(values.weekdayDay),
        weekdayEvening: pitchRules.eveningPrice(values.weekdayEvening),
        weekendDay: pitchRules.dayPrice(values.weekendDay),
        weekendEvening: pitchRules.eveningPrice(values.weekendEvening),
        eveningStartHour: pitchRules.eveningStartHour(values.eveningStartHour),
      },
      request: () =>
        updatePrices(pitch.id, {
          weekdayDay: Number(parsePrice(values.weekdayDay)),
          weekdayEvening: Number(parsePrice(values.weekdayEvening)),
          weekendDay: Number(parsePrice(values.weekendDay)),
          weekendEvening: Number(parsePrice(values.weekendEvening)),
          eveningStartHour: Number(values.eveningStartHour),
        }),
      onSuccess: (result) => {
        onSaved(result)
        showInfo('Değişiklikler kaydedildi.')
      },
    })
  }

  const field = (name: PriceName, label: string) => (
    <PriceField
      name={name}
      label={label}
      value={values[name]}
      onChange={(price) => {
        setValues((current) => ({ ...current, [name]: price }))
        clearErrors(name)
      }}
      error={errors[name] === undefined ? undefined : ''}
    />
  )

  return (
    <>
      <form ref={formRef} className="card pitch-edit-form" onSubmit={submit} noValidate data-testid="prices-form">
        {pitch.pricesMissing && (
          <div className="info-box icon-info-box" data-testid="prices-missing">
            <TriangleAlert size={18} aria-hidden />
            <p>
              <strong>Fiyatlar tamamlanmadan</strong> saha oyunculara görünmez.
            </p>
          </div>
        )}
        <h2 className="section-title">Hafta içi</h2>
        <FieldPair name="weekday" error={pricePairError(errors.weekdayDay, errors.weekdayEvening)}>
          {field('weekdayDay', 'Gündüz')}
          {field('weekdayEvening', 'Akşam')}
        </FieldPair>
        <h2 className="section-title">Hafta sonu</h2>
        <FieldPair
          name="weekend"
          helper="Cumartesi ve pazar."
          error={pricePairError(errors.weekendDay, errors.weekendEvening)}
        >
          {field('weekendDay', 'Gündüz')}
          {field('weekendEvening', 'Akşam')}
        </FieldPair>
        <SelectField
          name="eveningStartHour"
          label="Akşam fiyatı ne zaman başlasın?"
          helper="Gece yarısından sonraki saat, başladığı günün akşam fiyatıyla satılır."
          options={hourOptions}
          value={values.eveningStartHour}
          onChange={(eveningStartHour) => {
            setValues((current) => ({ ...current, eveningStartHour }))
            clearErrors('eveningStartHour')
          }}
          error={errors.eveningStartHour}
        />
        <p className="info-box">Yeni fiyat, yapılmış rezervasyonları ve ödemesi süren saatleri değiştirmez.</p>
        <Button type="submit" busy={busy} data-testid="submit">
          Kaydet
        </Button>
      </form>
      <LeaveGuard dirty={differs(values, saved)} busy={busy} text="Fiyatlarda yaptığın değişiklik silinir." />
    </>
  )
}

function valuesOf(prices: PitchPrices | null): Values {
  return {
    weekdayDay: priceInputText(prices?.weekdayDay ?? null),
    weekdayEvening: priceInputText(prices?.weekdayEvening ?? null),
    weekendDay: priceInputText(prices?.weekendDay ?? null),
    weekendEvening: priceInputText(prices?.weekendEvening ?? null),
    eveningStartHour: String(prices?.eveningStartHour ?? ''),
  }
}

/** Yazılar değil tutarlar karşılaştırılır: "1.500,00" ile "1500" aynıdır. */
function differs(values: Values, saved: PitchPrices | null): boolean {
  const names: PriceName[] = ['weekdayDay', 'weekdayEvening', 'weekendDay', 'weekendEvening']
  return (
    values.eveningStartHour !== String(saved?.eveningStartHour ?? '') ||
    names.some((name) =>
      values[name].trim() === '' ? saved !== null : saved === null || parsePrice(values[name]) !== saved[name],
    )
  )
}
