import { ChevronLeft } from 'lucide-react'

interface Props {
  title: string
  step: number
  /** Toplam adım. */
  steps: number
  onBack: () => void
  /** İstek sürerken geri dönülmez. */
  disabled: boolean
}

/** Adımlı formun başlığı ve ilerleme çizgisi. */
export function StepHeader({ title, step, steps, onBack, disabled }: Props) {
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
        <span className="auth-step-count">
          {step}/{steps}
        </span>
      </div>
      <div className="auth-steps" aria-hidden>
        {Array.from({ length: steps }, (_, index) => (
          <span key={index} className={index < step ? 'auth-step-done' : undefined} />
        ))}
      </div>
    </>
  )
}
