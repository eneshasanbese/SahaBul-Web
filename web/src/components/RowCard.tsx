import { ChevronRight, ExternalLink, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import './row-card.css'

/** Alt alta satırların durduğu kart. */
export function RowCard({ children }: { children: ReactNode }) {
  return <div className="card row-card">{children}</div>
}

interface RowProps {
  icon: LucideIcon
  label: string
  testId: string
}

/** Başka sayfayı açan satır. */
export function RowLink({ icon: Icon, label, testId, to }: RowProps & { to: string }) {
  return (
    <Link to={to} className="row" data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
      <ChevronRight size={16} aria-hidden />
    </Link>
  )
}

/** Başka siteyi yeni sekmede açan satır. */
export function RowExternalLink({ icon: Icon, label, testId, href }: RowProps & { href: string }) {
  return (
    <a href={href} target="_blank" rel="noopener noreferrer" className="row" data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
      <ExternalLink size={16} aria-hidden />
    </a>
  )
}

/** Pencere açan satır. */
export function RowButton({ icon: Icon, label, testId, onClick }: RowProps & { onClick: () => void }) {
  return (
    <button type="button" className="row" onClick={onClick} data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
      <ChevronRight size={16} aria-hidden />
    </button>
  )
}

/** Basılmayan satır; sağında durum etiketi durur. */
export function TagRow({ icon: Icon, label, testId, tag }: RowProps & { tag: ReactNode }) {
  return (
    <div className="row row-static" data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
      {tag}
    </div>
  )
}

/** İptal gibi, önce onay soran tehlikeli işlemin satırı. */
export function DangerRow({ icon: Icon, label, testId, onClick }: RowProps & { onClick: () => void }) {
  return (
    <button type="button" className="row row-danger" onClick={onClick} data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
    </button>
  )
}
