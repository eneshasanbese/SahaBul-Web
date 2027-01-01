import { useState, type FormEvent } from 'react'
import type { Province } from '../../api/provinces'
import type { Load } from '../../api/useLoad'
import { Button } from '../../components/Button'
import { FieldPair, SelectField } from '../../components/fields'
import { PlaceFields } from '../../components/filters'
import { dayDate } from '../../format/formats'
import { selectableDays, withSelected } from '../../format/hourOptions'
import { filterPositions, type AdFilter } from './adFilter'
import { levels, levelTexts, positionTexts } from './adTexts'

const emptyFilter: AdFilter = { provinceId: null, districtId: null, date: null, position: null, level: null }

interface Props {
  /** Uygulanmış filtre; form onun değerleriyle açılır. */
  filter: AdFilter
  provinces: Load<Province[]>
  onReloadProvinces: () => void
  onApply: (filter: AdFilter) => void
}

/** İlanların Filtrele formu. Seçimler "İlanları göster"e basınca uygulanır. */
export function AdFilterForm({ filter, provinces, onReloadProvinces, onApply }: Props) {
  const [values, setValues] = useState(filter)
  const change = (changes: Partial<AdFilter>) => setValues((current) => ({ ...current, ...changes }))

  const submit = (event: FormEvent) => {
    event.preventDefault()
    onApply(values)
  }

  return (
    <form className="filter-form" onSubmit={submit} data-testid="filter-form">
      <button
        type="button"
        className="link-button filter-clear"
        onClick={() => setValues(emptyFilter)}
        data-testid="clear-filter"
      >
        Temizle
      </button>
      <PlaceFields
        provinces={provinces}
        onReload={onReloadProvinces}
        provinceId={values.provinceId}
        districtId={values.districtId}
        onChange={(provinceId, districtId) => change({ provinceId, districtId })}
      />
      <SelectField
        name="date"
        label="Tarih"
        value={values.date ?? ''}
        onChange={(date) => change({ date: date || null })}
        options={withSelected(selectableDays(), values.date).map((day) => ({ value: day, label: dayDate(day) }))}
      />
      <FieldPair name="player">
        <SelectField
          name="position"
          label="Mevki"
          value={values.position ?? ''}
          onChange={(value) => change({ position: filterPositions.find((position) => position === value) ?? null })}
          options={filterPositions.map((value) => ({ value, label: positionTexts[value] }))}
        />
        <SelectField
          name="level"
          label="Seviye"
          value={values.level ?? ''}
          onChange={(value) => change({ level: levels.find((level) => level === value) ?? null })}
          options={levels.map((value) => ({ value, label: levelTexts[value] }))}
        />
      </FieldPair>
      <Button type="submit" data-testid="apply-filter">
        İlanları göster
      </Button>
    </form>
  )
}
