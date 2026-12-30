import type { ReactNode } from 'react'
import './auth-card.css'

/** Giriş ve kayıt formlarının kartı. Geniş ekranda solda site adı ve slogan durur. */
export function AuthCard({ children, compactBrand = false }: { children: ReactNode; compactBrand?: boolean }) {
  return (
    <div className="auth-card">
      <div className={compactBrand ? 'auth-brand auth-brand-wide-only' : 'auth-brand'}>
        <p className="auth-brand-name">SahaBul</p>
        <p>Boş saati gör, yerini ayırt.</p>
        <span className="auth-brand-line" aria-hidden />
      </div>
      <div className="auth-body">{children}</div>
    </div>
  )
}
