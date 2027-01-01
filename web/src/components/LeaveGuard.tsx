import { useEffect, type RefObject } from 'react'
import { useBlocker } from 'react-router'
import { paths } from '../routing/pages'
import { ConfirmDialog } from './ConfirmDialog'

interface Props {
  /** Kaydedilmemiş değişiklik var. */
  dirty: boolean
  /** Kaydetme sürüyor; bitene kadar çıkılmaz. */
  busy: boolean
  /** Çıkılırsa neyin silineceği. */
  text: string
  /** `true` yapılınca sorulmaz; kaydedince başka sayfa açan form kullanır. */
  leaving?: RefObject<boolean>
}

/** Kaydedilmemiş değişiklik varken başka sayfaya veya adreste duran başka sekmeye geçmeden önce sorar. */
export function LeaveGuard({ dirty, busy, text, leaving }: Props) {
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      (dirty || busy) &&
      leaving?.current !== true &&
      nextLocation.pathname + nextLocation.search !== currentLocation.pathname + currentLocation.search &&
      // Oturumu kapanan kişi Giriş'e gider
      nextLocation.pathname !== paths.login,
  )
  useEffect(() => {
    if (blocker.state === 'blocked' && busy) blocker.reset()
  }, [blocker, busy])

  if (blocker.state !== 'blocked' || busy) return null
  return (
    <ConfirmDialog
      title="Kaydetmeden çıkılsın mı?"
      text={text}
      confirmLabel="Kaydetmeden çık"
      cancelLabel="Düzenlemeye devam et"
      onConfirm={async () => blocker.proceed()}
      onCancel={() => blocker.reset()}
    />
  )
}
