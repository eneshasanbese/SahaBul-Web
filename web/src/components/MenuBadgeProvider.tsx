import { createContext, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { useLocation } from 'react-router'
import { countPendingBusinesses } from '../api/businesses'
import { countPendingComplaints } from '../api/complaints'
import { countUnreadNotifications } from '../api/notifications'
import { paths } from '../routing/pages'
import { useOnReturn } from '../routing/useOnReturn'
import { visitorOf, type Visitor } from '../routing/visitor'
import { useSession } from '../session/SessionProvider'

const unread = { [paths.notifications]: countUnreadNotifications }

/** Kişinin türü → menü düğmesinin adresi → üstündeki sayıyı getiren istek (docs/05, Alt menü). */
const sources: Partial<Record<Visitor, Record<string, () => Promise<number>>>> = {
  player: unread,
  pendingOwner: unread,
  owner: unread,
  employee: unread,
  admin: { [paths.businesses]: countPendingBusinesses, [paths.complaints]: countPendingComplaints },
}

interface MenuBadges {
  /** Menü düğmesinin adresi → sayı. */
  counts: Record<string, number>
  /** Sayıyı değiştiren bir işlemden sonra çağrılır. */
  refresh: () => void
}

const MenuBadgeContext = createContext<MenuBadges | null>(null)

export function useMenuBadges(): MenuBadges {
  return useContext(MenuBadgeContext)!
}

/** Menüdeki rozetlerin sayıları. Sayfa değişince ve siteye dönünce yenilenir; alınamayan sayı olduğu gibi kalır. */
export function MenuBadgeProvider({ children }: { children: ReactNode }) {
  const { user } = useSession()
  const { pathname } = useLocation()
  const visitor = visitorOf(user)
  const [counts, setCounts] = useState<Record<string, number>>({})
  const lastRefresh = useRef(0)

  const refresh = () => {
    const number = ++lastRefresh.current
    for (const [path, read] of Object.entries(sources[visitor] ?? {})) {
      read().then(
        (count) => {
          if (number === lastRefresh.current) setCounts((old) => ({ ...old, [path]: count }))
        },
        () => {},
      )
    }
  }
  const latest = useRef(refresh)
  latest.current = refresh

  useEffect(refresh, [visitor, pathname])
  useOnReturn(refresh)

  const badges = useMemo(() => ({ counts, refresh: () => latest.current() }), [counts])
  return <MenuBadgeContext value={badges}>{children}</MenuBadgeContext>
}
