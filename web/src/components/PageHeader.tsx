import { ChevronLeft } from 'lucide-react'
import './page-header.css'

interface Props {
  title: string
  /** Verilmezse geri düğmesi yoktur. */
  onBack?: () => void
  disabled?: boolean
}

/** Başka sayfadan açılan sayfanın başlığı, solunda geri düğmesiyle. */
export function PageHeader({ title, onBack, disabled }: Props) {
  return (
    <header className="page-header">
      {onBack && (
        <button type="button" onClick={onBack} disabled={disabled} aria-label="Geri" data-testid="back">
          <ChevronLeft size={22} aria-hidden />
        </button>
      )}
      <h1 className="page-title">{title}</h1>
    </header>
  )
}
