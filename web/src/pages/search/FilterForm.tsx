import { useEffect, useRef, useState, type FormEvent } from 'react'
import { shortErrorText } from '../../api/errors'
import type { Province } from '../../api/provinces'
import type { Load } from '../../api/useLoad'
import { Button } from '../../components/Button'
import { FieldPair, PriceField, SegmentedPicker, SelectField } from '../../components/fields'
import { dayDate, hourText } from '../../format/formats'
import { hasStarted, selectableDays, selectableHours } from '../../format/hourOptions'
import { parsePrice, priceInputText } from '../../format/price'
import type { PitchFilter } from './pitchFilter'

const ratings = [
  { value: 'any' as const, label: 'Fark etmez' },
  { value: '3' as const, label: '3 ve üstü' },
  { value: '4' as const, label: '4 ve üstü' },
]

interface Props {
  /** Uygulanmış filtre; form onun değerleriyle açılır. */
  filter: PitchFilter
  provinces: Load<Province[]>
  onReloadProvinces: () => void
  onApply: (filter: PitchFilter) => void
}

/** Filtrele formu. Seçimler "Sahaları göster"e basınca uygulanır. */
export function FilterForm({ filter, provinces, onReloadProvinces, onApply }: Props) {
  const [provinceId, setProvinceId] = useState(filter.provinceId)
  const [districtId, setDistrictId] = useState(filter.districtId)
  const [time, setTime] = useState(() => withoutStarted(filter.date, filter.hour))
  const [minPrice, setMinPrice] = useState(priceInputText(filter.minPrice))
  const [maxPrice, setMaxPrice] = useState(priceInputText(filter.maxPrice))
  const [rating, setRating] = useState<(typeof ratings)[number]['value']>(
    filter.minRating === 3 ? '3' : filter.minRating === 4 ? '4' : 'any',
  )
  const [timeError, setTimeError] = useState<string>()
  const [priceError, setPriceError] = useState<string>()
  const form = useRef<HTMLFormElement>(null)
  const focusError = useRef(false)

  useEffect(() => {
    if (!focusError.current) return
    focusError.current = false
    form.current?.querySelector<HTMLElement>('[aria-invalid="true"]:not(:disabled)')?.focus()
  })

  const allProvinces = provinces.status === 'ready' ? provinces.data : []
  const province = allProvinces.find((row) => row.id === provinceId)
  const { date, hour } = time
  const min = parsePrice(minPrice)
  const max = parsePrice(maxPrice)
  const reversed = typeof min === 'number' && typeof max === 'number' && max < min

  const changeProvince = (value: string) => {
    setProvinceId(value === '' ? null : Number(value))
    setDistrictId(null)
    // Tarih ve saat il olmadan aranamaz
    if (value === '') changeTime(null, null)
  }

  const changeTime = (newDate: string | null, newHour: number | null) => {
    setTime(withoutStarted(newDate, newHour))
    setTimeError(undefined)
  }

  const clear = () => {
    changeProvince('')
    setMinPrice('')
    setMaxPrice('')
    setPriceError(undefined)
    setRating('any')
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    // Form açıkken başlayan saat boşalır; kişi görmeden saatsiz aranmaz
    const now = withoutStarted(date, hour)
    setTime(now)
    const dropped = now.date !== date || now.hour !== hour
    const timeProblem =
      dropped || (now.date === null) !== (now.hour === null) ? 'Tarih ve saati birlikte seç.' : undefined
    const priceProblem =
      min === 'invalid' || max === 'invalid'
        ? 'Geçerli bir fiyat yaz.'
        : reversed
          ? 'En çok fiyat, en az fiyattan küçük olamaz.'
          : undefined
    setTimeError(timeProblem)
    setPriceError(priceProblem)
    if (timeProblem !== undefined || priceProblem !== undefined || min === 'invalid' || max === 'invalid') {
      focusError.current = true
      return
    }
    onApply({
      provinceId,
      districtId,
      date: now.date,
      hour: now.hour,
      minPrice: min,
      maxPrice: max,
      minRating: rating === 'any' ? null : Number(rating),
    })
  }

  return (
    <form ref={form} className="filter-form" onSubmit={submit} noValidate data-testid="filter-form">
      <button type="button" className="link-button filter-clear" onClick={clear} data-testid="clear-filter">
        Temizle
      </button>
      {provinces.status === 'error' ? (
        <div className="filter-provinces-error">
          <SelectField
            name="provinceId"
            label="İl"
            value=""
            onChange={changeProvince}
            options={[]}
            error={shortErrorText(provinces.error)}
            disabled
          />
          <button type="button" className="link-button" onClick={onReloadProvinces}>
            Yeniden dene
          </button>
        </div>
      ) : (
        <SelectField
          name="provinceId"
          label="İl"
          value={String(province?.id ?? '')}
          onChange={changeProvince}
          options={allProvinces.map(toOption)}
          placeholder={provinces.status === 'loading' ? 'Yükleniyor…' : undefined}
          disabled={provinces.status === 'loading'}
        />
      )}
      <SelectField
        name="districtId"
        label="İlçe"
        helper="İsteğe bağlı"
        value={String(districtId ?? '')}
        onChange={(value) => setDistrictId(value === '' ? null : Number(value))}
        options={province?.districts.map(toOption) ?? []}
        placeholder={province ? 'Bütün ilçeler' : undefined}
        disabled={!province}
      />
      <FieldPair name="time" helper={province ? undefined : 'Tarih ve saat için önce il seç.'} error={timeError}>
        <SelectField
          name="date"
          label="Tarih"
          value={date ?? ''}
          onChange={(value) => changeTime(value || null, hour)}
          options={withSelected(selectableDays(), date).map((day) => ({ value: day, label: dayDate(day) }))}
          error={timeError !== undefined && date === null ? '' : undefined}
          disabled={!province}
        />
        <SelectField
          name="hour"
          label="Saat"
          value={String(hour ?? '')}
          onChange={(value) => changeTime(date, value === '' ? null : Number(value))}
          options={withSelected(selectableHours(date), hour).map((row) => ({ value: String(row), label: hourText(row) }))}
          error={timeError !== undefined && date !== null && hour === null ? '' : undefined}
          disabled={!province}
        />
      </FieldPair>
      <FieldPair name="price" error={priceError}>
        <PriceField
          name="minPrice"
          label="En az fiyat"
          value={minPrice}
          onChange={(value) => {
            setMinPrice(value)
            setPriceError(undefined)
          }}
          error={priceError !== undefined && min === 'invalid' ? '' : undefined}
        />
        <PriceField
          name="maxPrice"
          label="En çok fiyat"
          value={maxPrice}
          onChange={(value) => {
            setMaxPrice(value)
            setPriceError(undefined)
          }}
          error={priceError !== undefined && (max === 'invalid' || reversed) ? '' : undefined}
        />
      </FieldPair>
      <div className="field">
        <span className="field-title">Puan</span>
        <SegmentedPicker name="minRating" label="Puan" options={ratings} value={rating} onChange={setRating} />
      </div>
      <Button type="submit" data-testid="apply-filter">
        Sahaları göster
      </Button>
    </form>
  )
}

const toOption = ({ id, name }: { id: number; name: string }) => ({ value: String(id), label: name })

/** Başlamış saati, günün saati kalmadıysa günü de boşaltır. */
function withoutStarted(date: string | null, hour: number | null) {
  if (date === null) return { date, hour }
  if (hasStarted(date, 23)) return { date: null, hour: null }
  return { date, hour: hour !== null && hasStarted(date, hour) ? null : hour }
}

/** Form açıkken listeden düşen seçili değer, "Sahaları göster"e basılana kadar alanda görünmeye devam eder. */
function withSelected<T extends string | number>(options: T[], selected: T | null): T[] {
  return selected === null || options.includes(selected) ? options : [...options, selected].sort((a, b) => (a < b ? -1 : 1))
}
