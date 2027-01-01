import { useEffect, useRef, type ReactNode } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router'
import { isInvited } from '../session/pendingInvitation'
import { useSession } from '../session/SessionProvider'
import { pathAfterLogin, paths, withReturnTo, type Page } from './pages'
import { visitorOf } from './visitor'

/** Sayfa bu kişiye açıksa gösterir. Girişsiz kişi Giriş'e, giriş yapan döneceği sayfaya veya ilk sayfasına gider. */
export function PageGate({ page, children }: { page: Page; children: ReactNode }) {
  const { user } = useSession()
  const location = useLocation()
  const visitor = visitorOf(user)
  const allowed = page.visitors.includes(visitor)

  useEffect(() => {
    if (allowed) document.title = `${page.title} · SahaBul`
  }, [allowed, page.title])

  if (allowed) return children
  if (visitor === 'guest') {
    return <Navigate to={withReturnTo(paths.login, location.pathname + location.search)} replace />
  }
  if (location.state?.goBack) return <GoBack key={location.key} />
  // Davet için giriş yapan kişi davete kaldığı yerden devam eder
  const returnTo =
    user !== null && isInvited(user.email) ? paths.invitation : new URLSearchParams(location.search).get('returnTo')
  return <Navigate to={pathAfterLogin(visitor, returnTo)} replace />
}

/**
 * Giriş, kişinin bulunduğu sayfadaki bir pencereden açıldıysa (`state: { goBack: true }`) o sayfaya geri dönülür;
 * aynı sayfa tarayıcı geçmişine ikinci kez eklenmez. Arada açılan giriş ve kayıt adımlarının hepsi geri alınır.
 */
function GoBack() {
  const navigate = useNavigate()
  const done = useRef(false)
  useEffect(() => {
    if (done.current) return
    done.current = true
    void navigate(-1)
  }, [])
  return null
}
