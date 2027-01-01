/**
 * Daveti kabul etmek için önce giriş yapması gereken kişinin e-postası ve kodu (FR-67). Yalnız bellekte durur;
 * adrese ve tarayıcının kaydına yazılmaz, sayfa yenilenince silinir.
 */
let pending: { email: string; code: string } | null = null

export function keepInvitation(email: string, code: string) {
  pending = { email, code }
}

export function forgetInvitation() {
  pending = null
}

/** Giriş'in e-posta alanına yazılır. */
export function invitedEmail(): string {
  return pending?.email ?? ''
}

export function isInvited(email: string): boolean {
  return pending !== null && pending.email.toLowerCase() === email.toLowerCase()
}

/** Bekleyen davet bu kişininse kodu, değilse boş. */
export function invitationCodeOf(email: string): string {
  return pending !== null && isInvited(email) ? pending.code : ''
}
