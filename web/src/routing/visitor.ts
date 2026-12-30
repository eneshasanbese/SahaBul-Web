import type { SessionUser } from '../session/user'

/** Siteyi kullanan kişinin türü. `pendingOwner`, işletmesi henüz onaylanmamış sahiptir. */
export type Visitor = 'guest' | 'player' | 'pendingOwner' | 'owner' | 'employee' | 'admin'

export function visitorOf(user: SessionUser | null): Visitor {
  switch (user?.role) {
    case undefined:
      return 'guest'
    case 'PLAYER':
      return 'player'
    case 'OWNER':
      return user.businessApproved ? 'owner' : 'pendingOwner'
    case 'EMPLOYEE':
      return 'employee'
    case 'ADMIN':
      return 'admin'
  }
}
