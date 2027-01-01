import { ChevronRight, SearchX, Users } from 'lucide-react'
import { useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { usePagedList } from '../../api/usePagedList'
import { reactivateUser, suspendUser, type UserSummary } from '../../api/users'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { PagedList } from '../../components/PagedList'
import { Initials } from '../../components/PersonRow'
import { SearchField } from '../../components/SearchField'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { useSearchText } from '../../components/useSearchText'
import { countText } from '../../format/formats'
import { useOnReturn } from '../../routing/useOnReturn'
import { UserDialog } from './UserDialog'
import { UserTags } from './UserTags'
import { suspendText } from './userTexts'
import './users.css'

/** Ekran 23: Kullanıcılar (FR-61). Arama adreste durur; yenileyince kaybolmaz. */
export function UsersPage() {
  const [params, setParams] = useSearchParams()
  const search = params.get('search')?.trim() ?? ''
  const users = usePagedList<UserSummary>('/api/admin/users', { search })
  const { showInfo } = useStrip()
  const [dialog, setDialog] = useState<{ kind: 'user' | 'suspend'; user: UserSummary } | null>(null)
  /** Cevabı gelmeyen işlem kaydedilmiş olabilir. */
  const failed = useRef(false)
  // İstek sürerken arama değişebilir; cevap o anki listeye yazılır
  const latestUsers = useRef(users)
  latestUsers.current = users
  useOnReturn(() => void users.refresh())

  const openUser = (user: UserSummary) => {
    failed.current = false
    setDialog({ kind: 'user', user })
  }

  const closeDialog = () => {
    setDialog(null)
    if (failed.current) void users.refresh()
  }

  const change = async (request: Promise<UserSummary>, doneText: string) => {
    let changed: UserSummary
    try {
      changed = await request
    } catch (error) {
      failed.current = true
      throw error
    }
    setDialog(null)
    const list = latestUsers.current
    // Yüklenen liste işlemden önce okunmuş olabilir; yeniden istenir
    if (list.dataNow() === null) void list.reload()
    else list.replace(changed)
    showInfo(`${changed.fullName} ${doneText}.`)
  }

  const totalItems = users.load.status === 'ready' ? users.load.data.totalItems : 0
  return (
    <div className="users-page">
      <h1 className="page-title">Kullanıcılar</h1>
      <UserSearch search={search} onSearch={(text) => setParams(text === '' ? {} : { search: text }, { replace: true })} />
      {search !== '' && totalItems > 0 && (
        <p className="search-count" role="status" data-testid="result-count">
          {countText(totalItems)} kullanıcı bulundu
        </p>
      )}
      <PagedList
        list={users}
        skeleton={Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} height={88} />
        ))}
        empty={
          search === '' ? (
            <StatusView
              testId="empty"
              icon={Users}
              title="Henüz kullanıcı yok"
              text="Kayıt olan kişiler burada görünür."
            />
          ) : (
            <StatusView
              testId="empty"
              icon={SearchX}
              title="Kullanıcı bulunamadı"
              text="Adı veya e-postayı kontrol edip yeniden ara."
            />
          )
        }
      >
        {(user) => <UserCard user={user} onClick={() => openUser(user)} />}
      </PagedList>
      {dialog?.kind === 'user' && (
        <UserDialog
          user={dialog.user}
          onSuspend={() => setDialog({ kind: 'suspend', user: dialog.user })}
          onReactivate={() => change(reactivateUser(dialog.user.id), 'yeniden açıldı')}
          onClose={closeDialog}
        />
      )}
      {dialog?.kind === 'suspend' && (
        <ConfirmDialog
          title={`${dialog.user.fullName} askıya alınsın mı?`}
          text={suspendText(dialog.user)}
          confirmLabel="Hesabı askıya al"
          cancelLabel="Vazgeç"
          onConfirm={() => change(suspendUser(dialog.user.id), 'askıya alındı')}
          onCancel={closeDialog}
        />
      )}
    </div>
  )
}

function UserSearch({ search, onSearch }: { search: string; onSearch: (text: string) => void }) {
  const { text, setText, take } = useSearchText(search, () => onSearch(take()))
  return (
    <form
      role="search"
      className="users-search"
      onSubmit={(event) => {
        event.preventDefault()
        if (text.trim() !== search) onSearch(take())
      }}
    >
      <SearchField label="Ad veya e-posta" value={text} onChange={setText} />
    </form>
  )
}

function UserCard({ user, onClick }: { user: UserSummary; onClick: () => void }) {
  return (
    <button type="button" className="card user-card" onClick={onClick} data-testid={`user-${user.id}`}>
      <Initials name={user.fullName} />
      <span className="user-card-texts">
        <strong>{user.fullName}</strong>
        <span className="user-card-email">{user.email}</span>
        <UserTags user={user} />
      </span>
      <ChevronRight size={16} aria-hidden />
    </button>
  )
}
