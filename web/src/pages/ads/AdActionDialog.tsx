import { useRef } from 'react'
import { changeJoinRequest, closeAd, type AdDetail, type AdParticipant } from '../../api/ads'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { rowText } from './adTexts'

/** Önce onay sorulan işlemler. `withdraw` ve `leave` isteği gönderenin, diğerleri ilan sahibinindir. */
export type AdAction = { kind: 'withdraw' } | { kind: 'leave' } | { kind: 'close' } | { kind: 'remove'; player: AdParticipant }

interface Props {
  ad: AdDetail
  action: AdAction
  /** İsteği gönderir ve dönen ilanı sayfaya yazar. */
  onConfirm: (request: () => Promise<AdDetail>) => Promise<void>
  /** `failed`: en az bir istek hata aldı; işlem yine de gerçekleşmiş olabilir. */
  onClose: (failed: boolean) => void
}

/** İlan ayrıntısındaki onay pencereleri. Arkada yenilenen ilanda yapılacak işlem kalmadıysa görünmez. */
export function AdActionDialog({ ad, action, onConfirm, onClose }: Props) {
  const failed = useRef(false)
  const content = contentOf(ad, action)
  if (content === null) return null
  const { request, ...texts } = content
  return (
    <ConfirmDialog
      cancelLabel="Vazgeç"
      {...texts}
      onConfirm={async () => {
        try {
          await onConfirm(request)
        } catch (error) {
          failed.current = true
          throw error
        }
      }}
      onCancel={() => onClose(failed.current)}
    />
  )
}

interface Content {
  title: string
  text: string
  confirmLabel: string
  cancelLabel?: string
  errorTexts?: Record<string, string>
  request: () => Promise<AdDetail>
}

function contentOf(ad: AdDetail, action: AdAction): Content | null {
  const mine = ad.myRequest
  switch (action.kind) {
    case 'withdraw':
      if (mine?.status !== 'PENDING') return null
      return {
        title: 'İstek geri çekilsin mi?',
        text: 'Bu ilana yeniden istek gönderemezsin.',
        confirmLabel: 'İsteği geri çek',
        request: () => changeJoinRequest(mine.id, 'withdraw'),
      }
    case 'leave':
      if (mine?.status !== 'ACCEPTED' || mine.matchCancelled) return null
      return {
        title: 'Katılımdan vazgeçilsin mi?',
        text: 'Yerin boşalır ve ilan sahibine bildirim gider. Bu ilana yeniden istek gönderemezsin.',
        confirmLabel: 'Katılımdan vazgeç',
        cancelLabel: 'Katılmaya devam et',
        errorTexts: { LAST_HOUR: 'Maça 1 saatten az kaldığı için vazgeçemezsin.' },
        request: () => changeJoinRequest(mine.id, 'leave'),
      }
    case 'remove': {
      const { id, playerName, positionId } = action.player
      const row = ad.positions.find((position) => position.id === positionId)
      if (row === undefined || !ad.participants?.some((player) => player.id === id)) return null
      return {
        title: `${playerName} çıkarılsın mı?`,
        text:
          `${rowText(row)} satırındaki yer boşalır. Oyuncuya bildirim gider ve bu ilana yeniden istek gönderemez.`,
        confirmLabel: 'Çıkar',
        errorTexts: {
          LAST_HOUR: 'Maça 1 saatten az kaldığı için oyuncu çıkarılamaz.',
          AD_CLOSED: 'İlan kapandığı için oyuncu çıkarılamaz.',
        },
        request: () => changeJoinRequest(id, 'remove'),
      }
    }
    case 'close': {
      if (ad.status === 'CLOSED') return null
      const alone = !ad.requests?.length && !ad.participants?.length
      return {
        title: 'İlan kapatılsın mı?',
        text: alone
          ? 'İlan yeniden açılmaz.'
          : 'Bekleyen istekler düşer ve ilan yeniden açılmaz. Kabul ettiğin oyuncular maça katılmaya devam eder, telefonlar görünür kalır.',
        confirmLabel: 'İlanı kapat',
        request: () => closeAd(ad.id),
      }
    }
  }
}
