import { Check, ChevronDown, Eye, EyeOff } from 'lucide-react'
import {
  useLayoutEffect,
  useRef,
  useState,
  type ClipboardEvent,
  type InputHTMLAttributes,
  type ReactNode,
  type Ref,
} from 'react'
import './fields.css'

interface FieldProps {
  /** Backend'deki alan adı; hata bu adla eşleşir. */
  name: string
  label: string
  value: string
  onChange: (value: string) => void
  helper?: string
  /** Boş metin, alanı yalnız kırmızı kenarla gösterir. */
  error?: string
}

type InputProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'name' | 'value' | 'onChange'> & {
  ref?: Ref<HTMLInputElement>
}

/** Kutunun içinde, yazının önünde ve arkasında duranlar. */
interface Sides {
  before?: ReactNode
  after?: ReactNode
}

export function TextField({
  name,
  label,
  value,
  onChange,
  helper,
  error,
  before,
  after,
  ...input
}: FieldProps & InputProps & Sides) {
  const message = error || helper
  return (
    <div className="field">
      <label htmlFor={name}>{label}</label>
      <div
        className={`field-box${error === undefined ? '' : ' field-box-error'}${input.disabled ? ' field-box-disabled' : ''}`}
      >
        {before}
        <input
          {...input}
          id={name}
          name={name}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          aria-invalid={error !== undefined}
          aria-describedby={message ? `${name}-message` : undefined}
          data-testid={`field-${name}`}
        />
        {after}
      </div>
      <FieldMessage name={name} helper={helper} error={error} />
    </div>
  )
}

export function FieldMessage({ name, helper, error }: { name: string; helper?: string; error?: string }) {
  if (error) {
    return (
      <p id={`${name}-message`} className="field-error" data-testid={`error-${name}`}>
        {error}
      </p>
    )
  }
  if (!helper) return null
  return (
    <p id={`${name}-message`} className="field-helper">
      {helper}
    </p>
  )
}

interface SelectFieldProps extends FieldProps {
  options: { value: string; label: string }[]
  /** Hiçbir şey seçilmemişken görünen satır; her zaman bir seçim varsa `null`. */
  placeholder?: string | null
  disabled?: boolean
}

/** Listeden seçilen değer. Seçilmemişse değeri boş metindir. */
export function SelectField({
  name,
  label,
  value,
  onChange,
  helper,
  error,
  options,
  placeholder = 'Seç',
  disabled = false,
}: SelectFieldProps) {
  return (
    <div className="field">
      <label htmlFor={name}>{label}</label>
      <div className={`field-box${error === undefined ? '' : ' field-box-error'}${disabled ? ' field-box-disabled' : ''}`}>
        <select
          id={name}
          name={name}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          disabled={disabled}
          className={value === '' ? 'select-empty' : undefined}
          aria-invalid={error !== undefined}
          aria-describedby={error || helper ? `${name}-message` : undefined}
          data-testid={`field-${name}`}
        >
          {placeholder !== null && <option value="">{placeholder}</option>}
          {options.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
        <ChevronDown size={18} className="select-arrow" aria-hidden />
      </div>
      <FieldMessage name={name} helper={helper} error={error} />
    </div>
  )
}

/** Değeri açılan pencerede seçilen alan. */
export function ButtonField({
  name,
  label,
  value,
  onClick,
  helper,
  error,
  disabled = false,
}: Omit<FieldProps, 'onChange'> & { onClick: () => void; disabled?: boolean }) {
  return (
    <div className="field">
      <label htmlFor={name}>{label}</label>
      <div className={`field-box${error === undefined ? '' : ' field-box-error'}${disabled ? ' field-box-disabled' : ''}`}>
        <button
          type="button"
          id={name}
          className="field-button"
          onClick={onClick}
          disabled={disabled}
          aria-invalid={error !== undefined}
          aria-describedby={error || helper ? `${name}-message` : undefined}
          data-testid={`field-${name}`}
        >
          {value}
        </button>
        <ChevronDown size={18} className="select-arrow" aria-hidden />
      </div>
      <FieldMessage name={name} helper={helper} error={error} />
    </div>
  )
}

/** Tutar yazılan alan; yazılanı `parsePrice` okur. */
export function PriceField({ onChange, ...props }: FieldProps) {
  return (
    <TextField
      {...props}
      inputMode="decimal"
      autoComplete="off"
      placeholder="TL"
      onChange={(text) => onChange(text.replace(/[^\d.,]/g, ''))}
    />
  )
}

/** Yan yana iki alan; yardım ve hata yazısı ikisi için ortaktır. Alanlara hata olarak boş metin verilir. */
export function FieldPair({ name, helper, error, children }: Pick<FieldProps, 'name' | 'helper' | 'error'> & { children: ReactNode }) {
  return (
    <div>
      <div className="field-pair">{children}</div>
      <FieldMessage name={name} helper={helper} error={error} />
    </div>
  )
}

export function PasswordField(props: FieldProps & InputProps) {
  const [visible, setVisible] = useState(false)
  const Icon = visible ? EyeOff : Eye
  return (
    <TextField
      {...props}
      type={visible ? 'text' : 'password'}
      after={
        <button
          type="button"
          className="field-icon"
          onClick={() => setVisible(!visible)}
          aria-label={visible ? 'Parolayı gizle' : 'Parolayı göster'}
        >
          <Icon size={18} aria-hidden />
        </button>
      }
    />
  )
}

/** Birkaç satırlık metin; altında yazılan karakter sayısı durur. */
export function TextAreaField({
  name,
  label,
  value,
  onChange,
  error,
  maxLength,
  placeholder,
  ref,
}: FieldProps & { maxLength: number; placeholder?: string; ref?: Ref<HTMLTextAreaElement> }) {
  return (
    <div className="field">
      <label htmlFor={name}>{label}</label>
      <div className={error === undefined ? 'field-box field-area' : 'field-box field-area field-box-error'}>
        <textarea
          ref={ref}
          id={name}
          name={name}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          maxLength={maxLength}
          placeholder={placeholder}
          aria-invalid={error !== undefined}
          aria-describedby={error ? `${name}-message` : undefined}
          data-testid={`field-${name}`}
        />
      </div>
      <div className="field-area-foot">
        <FieldMessage name={name} error={error} />
        <span data-testid={`count-${name}`}>
          {value.length}/{maxLength}
        </span>
      </div>
    </div>
  )
}

interface DigitProps {
  /** En çok kaç rakam yazılır. */
  digits: number
  /** Kaç rakamda bir ayraç konur; aralıklar farklıysa sırayla her birinin uzunluğu. */
  group?: number | number[]
  separator?: string
}

/** Yalnız rakam yazılan alan. Ayracı kendisi koyar: "4111 1111", "12/29". */
export function DigitField({
  digits,
  group = digits,
  separator = '',
  onChange,
  ...props
}: FieldProps & InputProps & Sides & DigitProps) {
  const input = useRef<HTMLInputElement>(null)
  const [caret, setCaret] = useState<{ at: number } | null>(null)

  const sizes = typeof group === 'number' ? Array<number>(Math.ceil(digits / group)).fill(group) : group
  const format = (text: string) => groupDigits(text.replace(/\D/g, '').slice(0, digits), sizes, separator)

  const change = (text: string) => {
    // İmleç, solundaki rakamlara göre yerinde kalır; ortadaki rakam düzeltilirken sona atlamaz
    const before = text.slice(0, input.current?.selectionStart ?? text.length)
    setCaret({ at: format(before).length })
    onChange(format(text))
  }

  useLayoutEffect(() => {
    if (caret !== null) input.current?.setSelectionRange(caret.at, caret.at)
  }, [caret])

  return (
    <TextField
      {...props}
      ref={input}
      inputMode="numeric"
      autoComplete="off"
      // Dolu alana yazılan rakam sondakini silmez
      maxLength={digits + separator.length * (sizes.length - 1)}
      onChange={change}
    />
  )
}

function groupDigits(digits: string, sizes: number[], separator: string): string {
  const parts: string[] = []
  let start = 0
  for (const size of sizes) {
    if (start < digits.length) parts.push(digits.slice(start, start + size))
    start += size
  }
  return parts.join(separator)
}

const PHONE_GROUPS = [3, 3, 2, 2]

/** İşletmenin cep, sabit hat veya 0850 numarası. Değeri "+90"sız 10 hanedir; "216 000 00 00" diye gruplanır. */
export function BusinessPhoneField({ value, onChange, ...props }: FieldProps & InputProps) {
  const change = (text: string) => onChange(text.replace(/\D/g, '').slice(0, 10))

  // Yapıştırılan "+90 216…" ve "0216…" alana sığmadığı için kesilirdi
  const paste = (event: ClipboardEvent<HTMLInputElement>) => {
    const digits = event.clipboardData.getData('text').replace(/\D/g, '')
    const local = digits.replace(/^(90|0)/, '')
    if (local === digits) return
    event.preventDefault()
    change(local)
  }

  return (
    <DigitField
      {...props}
      type="tel"
      digits={10}
      group={PHONE_GROUPS}
      separator=" "
      value={groupDigits(value, PHONE_GROUPS, ' ')}
      onChange={change}
      onPaste={paste}
    />
  )
}

/** Kartın arkasındaki 3 hane. Parola alanı değildir; tarayıcı kaydetmeyi önermez. */
export function CvvField(props: FieldProps & InputProps) {
  const [visible, setVisible] = useState(false)
  const Icon = visible ? EyeOff : Eye
  return (
    <DigitField
      {...props}
      digits={3}
      className={visible ? undefined : 'input-hidden-text'}
      after={
        <button
          type="button"
          className="field-icon"
          onClick={() => setVisible(!visible)}
          aria-label={visible ? "CVV'yi gizle" : "CVV'yi göster"}
        >
          <Icon size={18} aria-hidden />
        </button>
      }
    />
  )
}

interface CheckFieldProps extends Pick<FieldProps, 'name' | 'label' | 'error'> {
  checked: boolean
  onChange: (checked: boolean) => void
  ref?: Ref<HTMLInputElement>
}

/** Onay kutusu; yazısına basınca da işaretlenir. */
export function CheckField({ name, label, checked, onChange, error, ref }: CheckFieldProps) {
  return (
    <div>
      <label className="check">
        <input
          ref={ref}
          type="checkbox"
          name={name}
          checked={checked}
          onChange={(event) => onChange(event.target.checked)}
          aria-invalid={error !== undefined}
          aria-describedby={error ? `${name}-message` : undefined}
          data-testid={`field-${name}`}
        />
        <Check size={16} aria-hidden />
        {label}
      </label>
      <FieldMessage name={name} error={error} />
    </div>
  )
}

/** Cep telefonu. Değeri "+90"sız 10 hanedir. */
export function PhoneField({ onChange, ...props }: FieldProps & InputProps) {
  // Yapıştırılan "+90 5…" ve "05…" de kabul edilir
  const change = (text: string) =>
    onChange(
      text
        .replace(/\D/g, '')
        .replace(/^(90|0)(?=5)/, '')
        .slice(0, 10),
    )
  return (
    <TextField
      autoComplete="tel-national"
      {...props}
      type="tel"
      inputMode="numeric"
      placeholder="5XX XXX XX XX"
      onChange={change}
      before={<span className="field-prefix">+90</span>}
    />
  )
}

const CODE_LENGTH = 6

/** E-postayla gelen 6 haneli kod. Kutuların üstünde tek, saydam bir alan durur; yapıştırma böyle çalışır. */
export function CodeField({
  name,
  label,
  value,
  onChange,
  error,
  autoFocus = true,
}: FieldProps & { autoFocus?: boolean }) {
  return (
    <div className="field">
      <div className={error === undefined ? 'code' : 'code code-error'}>
        {Array.from({ length: CODE_LENGTH }, (_, index) => (
          <span key={index} className={index === value.length ? 'code-box code-box-next' : 'code-box'} aria-hidden>
            {value[index]}
          </span>
        ))}
        <input
          id={name}
          name={name}
          value={value}
          onChange={(event) => onChange(event.target.value.replace(/\D/g, '').slice(0, CODE_LENGTH))}
          inputMode="numeric"
          autoComplete="one-time-code"
          autoFocus={autoFocus}
          aria-label={label}
          aria-invalid={error !== undefined}
          aria-describedby={error ? `${name}-message` : undefined}
          data-testid={`field-${name}`}
        />
      </div>
      <FieldMessage name={name} error={error} />
    </div>
  )
}

interface PickerProps<T extends string> {
  name: string
  label: string
  options: { value: T; label: string }[]
  value: T
  onChange: (value: T) => void
}

/** Yan yana eşit parçalardan biri seçilir. */
export function SegmentedPicker<T extends string>({ name, label, options, value, onChange }: PickerProps<T>) {
  return (
    <div className="segments" role="radiogroup" aria-label={label}>
      {options.map((option) => (
        <label key={option.value} className="segment" data-testid={`${name}-${option.value}`}>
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
  )
}
