import { ChevronLeft } from 'lucide-react'

interface Props {
  title: string
  /** Tek adımlı formda ve sonuçta verilmez; sayı ve çizgi görünmez. */
  step?: number
  /** Toplam adım. */
  steps?: number
  onBack: () => void
  /** İstek sürerken geri dönülmez. */
  disabled?: boolean
}

/** Adımlı formun başlığı ve ilerleme çizgisi. */
export function StepHeader({ title, step = 0, steps = 0, onBack, disabled }: Props) {
  return (
    <>
      <div className="auth-step-header">
        <button
          type="button"
          className="auth-back"
          onClick={onBack}
          disabled={disabled}
          aria-label="Geri"
          data-testid="back"
        >
          <ChevronLeft size={22} aria-hidden />
        </button>
        <h1 className="auth-title">{title}</h1>
        {steps > 0 && (
          <span className="auth-step-count">
            {step}/{steps}
          </span>
        )}
      </div>
      {steps > 0 && (
        <div className="auth-steps" aria-hidden>
          {Array.from({ length: steps }, (_, index) => (
            <span key={index} className={index < step ? 'auth-step-done' : undefined} />
          ))}
        </div>
      )}
    </>
  )
}
