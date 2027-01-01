import type { UserSummary } from '../../api/users'

const SIGNED_OUT = 'Oturumu hemen kapanır ve giriş yapamaz.'
const RESTORED = 'Yeniden açınca hesap askıdan önceki durumuna döner.'

/** Askıya alma onayının açıklaması; etkisi role göre değişir (docs/05, Ekran 23). */
export function suspendText({ role, businessApproved }: UserSummary): string {
  if (role === 'PLAYER') {
    return `${SIGNED_OUT} Açık ilanı kapanır, cevaplanmamış istekleri düşer. Rezervasyonları ve kabul edildiği maçlar geçerli kalır.`
  }
  if (role === 'OWNER' && businessApproved) {
    return `${SIGNED_OUT} Sahaları oyunculara görünmez, yeni rezervasyon alınmaz. Yapılmış rezervasyonlar geçerli kalır; çalışanları yalnız takvimi görür ve rezervasyon iptal eder.`
  }
  return SIGNED_OUT
}

/** Askıdaki hesabın bilgi kutusu. */
export function reactivateText({ role, businessApproved }: UserSummary): string {
  if (role === 'PLAYER') return `${RESTORED} Kapanan ilanı yeniden açılmaz.`
  if (role === 'OWNER' && businessApproved) return `${RESTORED} İşletmesi eski hâline döner.`
  return RESTORED
}
