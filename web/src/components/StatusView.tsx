import type { LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import './status-view.css'

interface Props {
  icon: LucideIcon
  title: string
  text: string
  /** Yazının altındaki düğme veya bağlantı. */
  children?: ReactNode
  testId?: string
}

/** Sayfanın ortasında simge, başlık ve açıklama: hata, boş ve sonuç durumları. */
export function StatusView({ icon: Icon, title, text, children, testId = 'status-view' }: Props) {
  return (
    <section className="status-view" data-testid={testId}>
      <span className="status-view-icon">
        <Icon size={34} aria-hidden />
      </span>
      <h1>{title}</h1>
      <p>{text}</p>
      {children}
    </section>
  )
}
