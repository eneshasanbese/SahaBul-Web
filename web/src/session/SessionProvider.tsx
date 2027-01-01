import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { loadAccount } from '../api/account'
import { api, setExpiredHandler, setToken } from '../api/client'
import { ApiError, type AppError } from '../api/errors'
import { ErrorView } from '../components/ErrorView'
import { SplashView } from '../components/SplashView'
import { useStrip } from '../components/StripProvider'
import { paths } from '../routing/pages'
import type { SessionUser } from './user'

/** Oturum, tarayıcı kapanınca da sürer (FR-06); anahtar tarayıcının bu siteye ayrılan yerinde durur. */
const TOKEN_KEY = 'sahabul.token'

interface Session {
  /** Girişsiz kişide `null`. */
  user: SessionUser | null
  /** Giriş veya kayıt başarılı olunca oturumu başlatır. */
  start: (token: string, user: SessionUser) => void
  /** Kişinin değişen bilgilerini yazar; oturum bu arada kapandıysa bir şey yapmaz. */
  updateUser: (user: SessionUser) => void
  /** Başvurusu onaylanan sahibin oturumu, yeniden giriş yapmadan onaylı sahibinki olur. */
  markApproved: () => void
  /** Backend oturumu kapattıysa Giriş'i, nedenini yazarak açar. */
  expire: () => void
  /** Oturum önce backend'de kapanır; kapanamazsa tarayıcıdan da silinmez (FR-06). */
  logout: () => Promise<void>
}

const SessionContext = createContext<Session | null>(null)

export function useSession(): Session {
  const session = useContext(SessionContext)
  if (session === null) throw new Error('SessionProvider yok')
  return session
}

type State = { status: 'loading' } | { status: 'error'; error: AppError } | { status: 'ready'; user: SessionUser | null }

/** Oturum belli olana kadar sayfaları göstermez; Giriş bir an görünüp kaybolmaz. */
export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>({ status: 'loading' })
  const navigate = useNavigate()
  const { showInfo } = useStrip()

  const restore = useCallback(async () => {
    const token = localStorage.getItem(TOKEN_KEY)
    if (token === null) {
      setState({ status: 'ready', user: null })
      return
    }
    setToken(token)
    setState({ status: 'loading' })
    try {
      setState({ status: 'ready', user: await loadAccount() })
    } catch (error) {
      // 401'de oturum zaten silindi ve Giriş açıldı
      if (error instanceof ApiError && error.status === 401) return
      setState({ status: 'error', error: error as AppError })
    }
  }, [])

  const expire = () => {
    localStorage.removeItem(TOKEN_KEY)
    setToken(null)
    setState({ status: 'ready', user: null })
    navigate(paths.login, { replace: true })
    showInfo('Oturumun kapandı. Yeniden giriş yap.')
  }
  const latestExpire = useRef(expire)
  latestExpire.current = expire

  useEffect(() => {
    setExpiredHandler((token) => {
      // Eski oturumun geç gelen cevabı yeni oturumu kapatmaz
      if (localStorage.getItem(TOKEN_KEY) === token) latestExpire.current()
    })
  }, [])

  // Yukarıdakinden ayrıdır: navigate her sayfa değişiminde yenilenir, oturum ise yalnız açılışta sorulur
  useEffect(() => void restore(), [restore])

  useEffect(() => {
    // Başka sekmede giriş veya çıkış yapılınca bu sekme de o kişiyle baştan açılır
    const restart = (event: StorageEvent) => {
      if (event.key === TOKEN_KEY) window.location.replace('/')
    }
    window.addEventListener('storage', restart)
    return () => window.removeEventListener('storage', restart)
  }, [])

  const user = state.status === 'ready' ? state.user : null
  const session = useMemo<Session>(
    () => ({
      user,
      start: (token, startedUser) => {
        localStorage.setItem(TOKEN_KEY, token)
        setToken(token)
        setState({ status: 'ready', user: startedUser })
      },
      updateUser: (changedUser) =>
        setState((current) =>
          current.status === 'ready' && current.user !== null ? { status: 'ready', user: changedUser } : current,
        ),
      markApproved: () =>
        setState((current) =>
          current.status === 'ready' && current.user !== null
            ? { status: 'ready', user: { ...current.user, businessApproved: true } }
            : current,
        ),
      expire: () => latestExpire.current(),
      logout: async () => {
        await api.post('/api/auth/logout')
        localStorage.removeItem(TOKEN_KEY)
        // Site baştan açılır; çıkan kişinin sayfası ve verisi sonraki kişiye kalmaz
        window.location.replace(paths.login)
      },
    }),
    [user],
  )

  if (state.status === 'loading') return <SplashView />
  if (state.status === 'error') return <ErrorView error={state.error} onRetry={() => void restore()} />
  return <SessionContext value={session}>{children}</SessionContext>
}
