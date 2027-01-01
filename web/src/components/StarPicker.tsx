import { Star } from 'lucide-react'
import { FieldMessage } from './fields'
import './star-picker.css'

interface Props {
  name: string
  label: string
  /** Seçilmediyse `null`. */
  value: number | null
  onChange: (value: number) => void
  error?: string
}

/** 1-5 arası puan; seçilen yıldıza kadar olanlar dolar. */
export function StarPicker({ name, label, value, onChange, error }: Props) {
  return (
    <div className="field">
      <span className="field-title">{label}</span>
      <div tabIndex={-1} className="star-picker" role="radiogroup" aria-label={label} aria-invalid={error !== undefined}>
        {[1, 2, 3, 4, 5].map((star) => (
          <label
            key={star}
            className={value !== null && star <= value ? 'star-picker-filled' : undefined}
            data-testid={`field-${name}-${star}`}
          >
            <input
              type="radio"
              name={name}
              value={star}
              checked={star === value}
              onChange={() => onChange(star)}
              aria-label={`${star} yıldız`}
            />
            <Star size={34} fill="currentColor" aria-hidden />
          </label>
        ))}
      </div>
      <div className="star-picker-message">
        <FieldMessage name={name} error={error} />
      </div>
    </div>
  )
}
