import { ChevronRight, type LucideIcon } from 'lucide-react'
import { Link } from 'react-router'
import './record-row.css'

interface Props {
  icon: LucideIcon
  title: string
  text: string
  /** Verilirse satır bu sayfayı açar. */
  to?: string
  testId: string
}

/** Bir işlemi engelleyen kayıt: simge, başlık ve açıklama. */
export function RecordRow({ icon: Icon, title, text, to, testId }: Props) {
  const content = (
    <>
      <span className="record-icon">
        <Icon size={16} aria-hidden />
      </span>
      <span className="record-texts">
        <strong>{title}</strong>
        <span>{text}</span>
      </span>
    </>
  )
  if (to === undefined) {
    return (
      <div className="record" data-testid={testId}>
        {content}
      </div>
    )
  }
  return (
    <Link to={to} className="record" data-testid={testId}>
      {content}
      <ChevronRight size={16} aria-hidden />
    </Link>
  )
}
