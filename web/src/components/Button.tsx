import type { ButtonHTMLAttributes } from 'react'
import { Link, type LinkProps } from 'react-router'
import { Spinner } from './Spinner'
import './button.css'

type Variant = 'primary' | 'secondary' | 'danger'

interface Props extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: Variant
  /** İstek sürüyor: düğmeye basılmaz, yazısının yerinde yükleniyor işareti döner. */
  busy?: boolean
}

export function Button({ variant = 'primary', busy = false, disabled, children, ...rest }: Props) {
  return (
    <button type="button" {...rest} className={`button button-${variant}`} disabled={disabled || busy} aria-busy={busy}>
      <span className={busy ? 'button-text-hidden' : undefined}>{children}</span>
      {busy && <Spinner size={20} />}
    </button>
  )
}

/** Düğme görünümünde, başka sayfayı açan bağlantı. */
export function ButtonLink({ variant = 'primary', ...rest }: LinkProps & { variant?: Variant }) {
  return <Link {...rest} className={`button button-${variant}`} />
}
