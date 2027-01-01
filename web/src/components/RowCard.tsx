import { ChevronRight, ExternalLink, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { Spinner } from './Spinner'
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

/** Başka sayfayı açan satır; `value` sağda yazar. */
export function RowLink({ icon: Icon, label, testId, to, value }: RowProps & { to: string; value?: string }) {
  return (
    <Link to={to} className="row" data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
      {value !== undefined && <span className="row-value">{value}</span>}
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

/** Pencere açan satır; `value` sağda yazar. */
export function RowButton({
  icon: Icon,
  label,
  testId,
  onClick,
  value,
}: RowProps & { onClick: () => void; value?: string }) {
  return (
    <button type="button" className="row" onClick={onClick} data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
      {value !== undefined && <span className="row-value">{value}</span>}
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

/** İşlemi hemen yapan satır; istek sürerken basılmaz ve sağında yükleniyor işareti döner. */
export function ActionRow({
  icon: Icon,
  label,
  testId,
  onClick,
  busy = false,
}: RowProps & { onClick: () => void; busy?: boolean }) {
  return (
    <button type="button" className="row row-action" onClick={onClick} disabled={busy} data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
      {busy && <Spinner size={18} />}
    </button>
  )
}

/** Açık veya kapalı olan ayarın satırı; her yerine basılır. */
export function SwitchRow({
  icon: Icon,
  name,
  label,
  checked,
  onChange,
}: {
  icon?: LucideIcon
  name: string
  label: string
  checked: boolean
  onChange: (checked: boolean) => void
}) {
  return (
    <label className="row">
      {Icon && <Icon size={18} aria-hidden />}
      <span>{label}</span>
      <input
        type="checkbox"
        role="switch"
        className="switch"
        name={name}
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
        data-testid={`field-${name}`}
      />
    </label>
  )
}

/** İptal gibi, önce onay soran tehlikeli işlemin satırı. */
export function DangerRow({
  icon: Icon,
  label,
  testId,
  onClick,
  disabled,
}: RowProps & { onClick: () => void; disabled?: boolean }) {
  return (
    <button type="button" className="row row-danger" onClick={onClick} disabled={disabled} data-testid={testId}>
      <Icon size={18} aria-hidden />
      <span>{label}</span>
    </button>
  )
}
