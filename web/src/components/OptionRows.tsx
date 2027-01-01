import { FieldMessage } from './fields'
import './option-rows.css'

interface Props<T extends string> {
  name: string
  label: string
  options: { value: T; label: string }[]
  /** Seçilmediyse `null`. */
  value: T | null
  onChange: (value: T) => void
  error?: string
}

/** Alt alta seçeneklerden biri seçilir. */
export function OptionRows<T extends string>({ name, label, options, value, onChange, error }: Props<T>) {
  return (
    <div>
      <div
        tabIndex={-1}
        className="option-rows"
        role="radiogroup"
        aria-label={label}
        aria-invalid={error !== undefined}
        aria-describedby={error ? `${name}-message` : undefined}
      >
        {options.map((option) => (
          <label key={option.value} data-testid={`field-${name}-${option.value}`}>
            <input
              type="radio"
              name={name}
              value={option.value}
              checked={option.value === value}
              onChange={() => onChange(option.value)}
            />
            {option.label}
          </label>
        ))}
      </div>
      <FieldMessage name={name} error={error} />
    </div>
  )
}
