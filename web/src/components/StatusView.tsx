import type { LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Spinner } from './Spinner'
import './status-view.css'

interface Props {
  /** Verilmezse yerinde yükleniyor işareti döner. */
  icon?: LucideIcon
  title: string
  text: ReactNode
  /** Yazının altındaki düğme veya bağlantı. */
  children?: ReactNode
  testId?: string
}

/** Sayfanın ortasında simge, başlık ve açıklama: hata, boş ve sonuç durumları. */
export function StatusView({ icon: Icon, title, text, children, testId = 'status-view' }: Props) {
  return (
    <section className="status-view" data-testid={testId}>
      {Icon ? (
        <span className="status-view-icon">
          <Icon size={34} aria-hidden />
        </span>
      ) : (
        <Spinner size={24} />
      )}
      <h1>{title}</h1>
      <p>{text}</p>
      {children}
    </section>
  )
}
