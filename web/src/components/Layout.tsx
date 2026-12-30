import { LogOut } from 'lucide-react'
import { useLayoutEffect, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigationType } from 'react-router'
import type { AppError } from '../api/errors'
import { countText } from '../format/formats'
import { homePaths, menus } from '../routing/pages'
import { visitorOf } from '../routing/visitor'
import { useSession } from '../session/SessionProvider'
import { useMenuBadges } from './MenuBadgeProvider'
import { useStrip } from './StripProvider'
import './layout.css'

/** Bütün sayfaların çerçevesi: üstte site adı, menü ve çıkış. Dar ekranda menü alta iner. */
export function Layout() {
  const { user, logout } = useSession()
  const { showError } = useStrip()
  const { counts } = useMenuBadges()
  const [leaving, setLeaving] = useState(false)
  const visitor = visitorOf(user)

  const { pathname, state } = useLocation()
  const navigationType = useNavigationType()

  // Yeni açılan sayfa en üstten başlar; geri tuşuyla dönülen sayfa bırakıldığı yerde kalır.
  // Yandaki ayrıntıyı değiştiren bağlantı (`state: { keepScroll: true }`) listeyi başa sarmaz.
  useLayoutEffect(() => {
    if (navigationType !== 'POP' && !state?.keepScroll) window.scrollTo(0, 0)
  }, [pathname])

  const leave = async () => {
    setLeaving(true)
    try {
      await logout()
    } catch (error) {
      showError(error as AppError, () => void leave())
    } finally {
      setLeaving(false)
    }
  }

  return (
    <div className="layout">
      <header className="header">
        <div className="header-inner">
          <Link to={homePaths[visitor]} className="brand">
            <img src="/favicon.svg" alt="" width={28} height={28} />
            SahaBul
          </Link>
          <nav className="menu" aria-label="Ana menü">
            {menus[visitor].map(({ label, path, icon: Icon }) => (
              <NavLink key={path} to={path} className="menu-item" data-testid={`menu-${path.slice(1)}`}>
                <span className="menu-icon">
                  <Icon size={20} aria-hidden />
                  {(counts[path] ?? 0) > 0 && (
                    <span className="menu-badge" data-testid={`badge-${path.slice(1)}`}>
                      {countText(counts[path]!)}
                    </span>
                  )}
                </span>
                <span>{label}</span>
              </NavLink>
            ))}
          </nav>
          {user !== null && (
            <div className="header-user">
              <span className="header-name" data-testid="user-name">
                {user.fullName}
              </span>
              <button type="button" className="logout" onClick={leave} disabled={leaving} data-testid="logout">
                <LogOut size={18} aria-hidden />
                Çıkış yap
              </button>
            </div>
          )}
        </div>
      </header>
      <main className="content">
        <Outlet />
      </main>
    </div>
  )
}
