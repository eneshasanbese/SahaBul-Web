import { Flag } from 'lucide-react'
import './complaint-flag.css'

interface Props {
  /** Backend'in iki alanı; bayrak yalnız bunlara göre çizilir. */
  content: { complainable: boolean; complained: boolean }
  /** "Yorumu şikâyet et" */
  label: string
  size?: number
  /** Test adı `complain-<name>`, şikâyet edilmişse `complained-<name>` olur. */
  name: string
  onClick: () => void
}

/** İçeriği şikâyet etme bayrağı. Kişi şikâyet ettiyse doludur ve basılmaz; şikâyet edemiyorsa yoktur. */
export function ComplaintFlag({ content, label, size = 16, name, onClick }: Props) {
  if (content.complained) {
    return (
      <span className="complaint-flag" role="img" aria-label="Şikâyet ettin" data-testid={`complained-${name}`}>
        <Flag size={size} fill="currentColor" aria-hidden />
      </span>
    )
  }
  if (!content.complainable) return null
  return (
    <button type="button" className="complaint-flag" onClick={onClick} aria-label={label} data-testid={`complain-${name}`}>
      <Flag size={size} aria-hidden />
    </button>
  )
}
