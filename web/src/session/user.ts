export type UserRole = 'PLAYER' | 'OWNER' | 'EMPLOYEE' | 'ADMIN'

/** Rol etiketinin yazısı. */
export const roleTexts: Record<UserRole, string> = {
  PLAYER: 'Oyuncu',
  OWNER: 'İşletme sahibi',
  EMPLOYEE: 'Çalışan',
  ADMIN: 'Yönetici',
}

/** Oturumu açık olan kişi; `GET /api/account` cevabı. */
export interface SessionUser {
  fullName: string
  email: string
  /** "+90" ile başlar; yöneticinin telefonu yoktur. */
  phone: string | null
  role: UserRole
  /** İşletmesi onaylandı mı; yalnız sahipte anlamlıdır. */
  businessApproved: boolean
}
