import type { UserSummary } from '../../api/users'
import { Tag } from '../../components/Tag'
import { roleTexts } from '../../session/user'

interface Props {
  user: UserSummary
  /** "Aktif" yalnız pencerede yazar. */
  inDialog?: boolean
}

/** Kullanıcının rolü ve tek durum etiketi. */
export function UserTags({ user, inDialog = false }: Props) {
  const place = inDialog ? 'dialog' : user.id
  return (
    <span className="user-tags">
      <Tag tone="positive" testId={`role-${place}`}>
        {roleTexts[user.role]}
      </Tag>
      {user.suspendedAt !== null ? (
        <Tag tone="negative" testId={`status-${place}`}>
          Askıda
        </Tag>
      ) : (
        (user.status !== 'ACTIVE' || inDialog) && (
          <Tag tone="neutral" testId={`status-${place}`}>
            {statusTexts[user.status]}
          </Tag>
        )
      )}
    </span>
  )
}

const statusTexts: Record<UserSummary['status'], string> = {
  UNVERIFIED: 'Doğrulanmamış',
  PASSIVE: 'Pasif',
  ACTIVE: 'Aktif',
}
