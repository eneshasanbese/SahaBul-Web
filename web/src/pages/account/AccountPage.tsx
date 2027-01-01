import { Lock, Mail, Moon, Smartphone, Store, User, Users } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { loadAccount } from '../../api/account'
import { InfoCard, type Info } from '../../components/InfoCard'
import { Initials } from '../../components/PersonRow'
import { RowButton, RowCard, RowLink } from '../../components/RowCard'
import { Tag } from '../../components/Tag'
import { useIsOpen } from '../../components/useIsOpen'
import { phoneText } from '../../format/formats'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { useSession } from '../../session/SessionProvider'
import type { SessionUser, UserRole } from '../../session/user'
import { savedTheme, selectTheme } from '../../styles/theme'
import { NameDialog, PasswordDialog, PhoneDialog, ThemeDialog, themeTexts } from './AccountDialogs'
import './account.css'

const roleTexts: Record<UserRole, string> = {
  PLAYER: 'Oyuncu',
  OWNER: 'İşletme sahibi',
  EMPLOYEE: 'Çalışan',
  ADMIN: 'Yönetici',
}

/** Ekran 5: Hesabım. Çıkış, her sayfada görünen üst menüdedir. */
export function AccountPage() {
  const { user } = useSession()
  // Oturum düşünce sayfa, Giriş açılana kadar bir an daha durur
  return user === null ? null : <Account user={user} />
}

function Account({ user }: { user: SessionUser }) {
  const { updateUser } = useSession()
  const [dialog, setDialog] = useState<'name' | 'phone' | 'password' | 'theme' | null>(null)
  const [theme, setTheme] = useState(savedTheme)
  const open = useIsOpen()
  /** Her değişiklikte artar; değişiklikten önce istenen eski bilgi yenisinin üstüne yazılmaz. */
  const changes = useRef(0)

  /** Bilgileri arkada yeniler. Yenilenemezse eldeki bilgiler kalır. */
  const refresh = async () => {
    const before = changes.current
    try {
      const latest = await loadAccount()
      if (open.current && before === changes.current) updateUser(latest)
    } catch {
      // Oturum düştüyse Giriş zaten açıldı
    }
  }
  useEffect(() => void refresh(), [])
  useOnReturn(() => void refresh())

  const change = (changed: SessionUser) => {
    changes.current++
    updateUser(changed)
  }
  const close = () => setDialog(null)

  const info: Info[] = [{ name: 'email', label: 'E-posta', value: user.email }]
  if (user.phone !== null) info.push({ name: 'phone', label: 'Telefon', value: phoneText(user.phone) })

  return (
    <div className="account-page">
      <h1 className="page-title">Hesabım</h1>
      <div className="account-profile">
        <Initials name={user.fullName} />
        <div>
          <h2 data-testid="full-name">{user.fullName}</h2>
          <Tag tone="positive" testId="role">
            {roleTexts[user.role]}
          </Tag>
        </div>
      </div>
      <InfoCard items={info} />
      {user.role === 'OWNER' && user.businessApproved && (
        <RowCard>
          <RowLink icon={Store} label="İşletmem" to={paths.accountBusiness} testId="open-business" />
          <RowLink icon={Users} label="Çalışanlar" to={paths.employees} testId="open-employees" />
        </RowCard>
      )}
      <RowCard>
        {/* Yöneticinin adı değişmez, telefonu yoktur (FR-08) */}
        {user.role !== 'ADMIN' && (
          <>
            <RowButton icon={User} label="Adı değiştir" onClick={() => setDialog('name')} testId="change-name" />
            <RowButton
              icon={Smartphone}
              label="Telefonu değiştir"
              onClick={() => setDialog('phone')}
              testId="change-phone"
            />
          </>
        )}
        <RowButton
          icon={Lock}
          label="Parolayı değiştir"
          onClick={() => setDialog('password')}
          testId="change-password"
        />
        {user.role === 'PLAYER' && (
          <RowLink icon={Mail} label="Çalışan davetini kabul et" to={paths.invitation} testId="open-invitation" />
        )}
        <RowButton
          icon={Moon}
          label="Tema"
          value={themeTexts[theme]}
          onClick={() => setDialog('theme')}
          testId="change-theme"
        />
      </RowCard>
      {dialog === 'name' && <NameDialog user={user} onChanged={change} onClose={close} />}
      {dialog === 'phone' && <PhoneDialog user={user} onChanged={change} onClose={close} />}
      {dialog === 'password' && <PasswordDialog onClose={close} />}
      {dialog === 'theme' && (
        <ThemeDialog
          theme={theme}
          onSelect={(selected) => {
            selectTheme(selected)
            setTheme(selected)
            close()
          }}
          onClose={close}
        />
      )}
    </div>
  )
}
