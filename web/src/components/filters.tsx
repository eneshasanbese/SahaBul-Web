import { SlidersHorizontal, X } from 'lucide-react'
import type { ReactNode } from 'react'
import type { Province } from '../api/provinces'
import { shortErrorText } from '../api/errors'
import type { Load } from '../api/useLoad'
import { Dialog } from './Dialog'
import { SelectField } from './fields'
import './filters.css'

interface LayoutProps {
  form: ReactNode
  wide: boolean
  /** Dar ekranda filtre penceresi açık. */
  open: boolean
  onClose: () => void
  /** Filtrenin yanındaki liste. */
  children: ReactNode
}

/** Filtre formu geniş ekranda listenin solunda, dar ekranda pencerede durur. */
export function FilterLayout({ form, wide, open, onClose, children }: LayoutProps) {
  return (
    <div className="filter-layout">
      {wide && (
        <aside className="filter-panel" aria-label="Filtrele">
          <h2>Filtrele</h2>
          {form}
        </aside>
      )}
      <div className="filter-results">{children}</div>
      {!wide && open && (
        <Dialog title="Filtrele" onClose={onClose} testId="filter-dialog">
          {form}
        </Dialog>
      )}
    </div>
  )
}

/** Dar ekranda filtre penceresini açar; üstünde seçili filtrelerin sayısı durur. */
export function FilterButton({ count, onClick }: { count: number; onClick: () => void }) {
  return (
    <button
      type="button"
      className="filter-button"
      onClick={onClick}
      aria-label={count === 0 ? 'Filtrele' : `Filtrele, ${count} filtre seçili`}
      data-testid="open-filter"
    >
      <SlidersHorizontal size={20} aria-hidden />
      {count > 0 && <span className="filter-count">{count}</span>}
    </button>
  )
}

export interface FilterChip<F> {
  name: string
  text: string
  /** Etiket kalkınca kalan filtre. */
  rest: F
}

/** Seçili filtreler; basılan kalkar. */
export function FilterChips<F>({ chips, onApply }: { chips: FilterChip<F>[]; onApply: (filter: F) => void }) {
  if (chips.length === 0) return null
  return (
    <div className="filter-chips">
      {chips.map((chip) => (
        <button
          key={chip.name}
          type="button"
          className="filter-chip"
          onClick={() => onApply(chip.rest)}
          aria-label={`${chip.text} filtresini kaldır`}
          data-testid={`chip-${chip.name}`}
        >
          <span>{chip.text}</span>
          <X size={14} aria-hidden />
        </button>
      ))}
    </div>
  )
}

/** İl ve ilçe etiketinin yazısı. İl adları gelmediyse veya il listede yoksa "Seçilen il" yazar. */
export function placeText(provinces: Province[], provinceId: number, districtId: number | null): string {
  const province = provinces.find((row) => row.id === provinceId)
  const district = province?.districts.find((row) => row.id === districtId)
  const names = [province?.name ?? 'Seçilen il', district?.name]
  return names.filter((name) => name !== undefined).join(', ')
}

interface PlaceFieldsProps {
  provinces: Load<Province[]>
  onReload: () => void
  provinceId: number | null
  districtId: number | null
  /** İl değişince ilçe boşalır. */
  onChange: (provinceId: number | null, districtId: number | null) => void
}

/** İl ve ona bağlı ilçe. */
export function PlaceFields({ provinces, onReload, provinceId, districtId, onChange }: PlaceFieldsProps) {
  const allProvinces = provinces.status === 'ready' ? provinces.data : []
  const province = allProvinces.find((row) => row.id === provinceId)
  const changeProvince = (value: string) => onChange(value === '' ? null : Number(value), null)
  return (
    <>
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
          <button type="button" className="link-button" onClick={onReload}>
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
        onChange={(value) => onChange(provinceId, value === '' ? null : Number(value))}
        options={province?.districts.map(toOption) ?? []}
        placeholder={province ? 'Bütün ilçeler' : undefined}
        disabled={!province}
      />
    </>
  )
}

const toOption = ({ id, name }: { id: number; name: string }) => ({ value: String(id), label: name })
