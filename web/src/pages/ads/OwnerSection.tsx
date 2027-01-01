import { UserMinus, X } from 'lucide-react'
import type { AdDetail, IncomingRequest } from '../../api/ads'
import { Button } from '../../components/Button'
import { PersonRow } from '../../components/PersonRow'
import { DangerRow, RowCard } from '../../components/RowCard'
import type { AdAction } from './AdActionDialog'
import { rowText } from './adTexts'
import { WantedPlayers } from './WantedPlayers'

interface Props {
  ad: AdDetail
  /** Cevabı gönderilen istek; bitene kadar diğerlerine de cevap verilmez. */
  answering: { id: number; answer: Answer } | null
  onAnswer: (requestId: number, answer: Answer) => void
  onAction: (action: AdAction) => void
}

export type Answer = 'accept' | 'reject'

/** İlan ayrıntısında, ilan sahibinin gördükleri (FR-52, FR-53, FR-72). */
export function OwnerSection({ ad, answering, onAnswer, onAction }: Props) {
  const open = ad.status !== 'CLOSED'
  const stateText = stateTextOf(ad)
  const participants = ad.participants ?? []
  return (
    <>
      {stateText !== null && (
        <p className="info-box" data-testid="ad-state">
          {stateText}
        </p>
      )}
      {open && (
        <>
          <h2 className="section-title">Aranan oyuncular</h2>
          <WantedPlayers rows={ad.positions} own />
          <Requests ad={ad} answering={answering} onAnswer={onAnswer} />
        </>
      )}
      {participants.length > 0 && (
        <>
          <h2 className="section-title">Katılanlar ({participants.length})</h2>
          <div className="card">
            {participants.map((player) => (
              <PersonRow
                key={player.id}
                name={player.playerName}
                description={rowTextOf(ad, player)}
                phone={player.phone}
                action={
                  open &&
                  !ad.lastHour && (
                    <button
                      type="button"
                      className="person-button person-button-danger"
                      onClick={() => onAction({ kind: 'remove', player })}
                      aria-label={`${player.playerName} çıkar`}
                      data-testid={`remove-${player.id}`}
                    >
                      <UserMinus size={20} aria-hidden />
                    </button>
                  )
                }
                testId={`participant-${player.id}`}
              />
            ))}
          </div>
        </>
      )}
      {open && (
        <>
          <p className="ad-note">Kabul ettiğin oyuncularla birbirinizin telefonunu görürsünüz.</p>
          <RowCard>
            <DangerRow icon={X} label="İlanı kapat" onClick={() => onAction({ kind: 'close' })} testId="close-ad" />
          </RowCard>
        </>
      )}
    </>
  )
}

function stateTextOf({ status, closeReason }: AdDetail): string | null {
  if (status === 'OPEN') return null
  if (status === 'FULL') return 'Bütün yerler doldu. Biri ayrılırsa ilan yeniden açılır.'
  if (closeReason === null) return 'Maça 30 dakikadan az kaldığı için ilan kapandı.'
  return {
    OWNER: 'İlanı kapattın.',
    BOOKING_CANCELLED: 'Rezervasyon iptal edildiği için ilan kapandı.',
    REMOVED: 'İlan yönetici tarafından kaldırıldı.',
    SUSPENDED: 'Hesabın askıya alındığı için ilan kapandı.',
  }[closeReason]
}

/** Cevap bekleyen istekler, geliş sırasıyla. */
function Requests({ ad, answering, onAnswer }: Omit<Props, 'onAction'>) {
  const requests = ad.requests ?? []
  if (requests.length === 0) {
    return (
      <>
        <h2 className="section-title">İstekler</h2>
        <p className="ad-note" data-testid="no-requests">
          {ad.totalRequestCount === 0
            ? 'Henüz istek yok. Yeni istek gelince bildirim alırsın.'
            : 'Cevap bekleyen istek yok.'}
        </p>
      </>
    )
  }
  return (
    <>
      <h2 className="section-title">İstekler ({requests.length})</h2>
      {requests.map((request) => {
        const full = ad.positions.some((row) => row.id === request.positionId && row.openCount === 0)
        const button = (answer: Answer) => ({
          variant: 'secondary' as const,
          onClick: () => onAnswer(request.id, answer),
          busy: answering?.id === request.id && answering.answer === answer,
          'data-testid': `${answer}-${request.id}`,
        })
        return (
          <div key={request.id} className="card ad-incoming" data-testid={`incoming-${request.id}`}>
            <PersonRow
              name={request.playerName}
              description={`${rowTextOf(ad, request)} için istek`}
              testId={`incoming-person-${request.id}`}
            />
            <div className="ad-incoming-buttons">
              <Button {...button('reject')} disabled={answering !== null}>
                Reddet
              </Button>
              <Button {...button('accept')} disabled={answering !== null || full}>
                Kabul et
              </Button>
            </div>
            {full && <p className="ad-note">Bu satır dolu. Bir oyuncu ayrılırsa kabul edebilirsin.</p>}
          </div>
        )
      })}
    </>
  )
}

const rowTextOf = (ad: AdDetail, { positionId }: IncomingRequest) =>
  rowText(ad.positions.find(({ id }) => id === positionId)!)
