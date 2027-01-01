import { Phone, TriangleAlert, X } from 'lucide-react'
import type { AdDetail, MyJoinRequest } from '../../api/ads'
import { PersonRow } from '../../components/PersonRow'
import { DangerRow } from '../../components/RowCard'
import { dateAt } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { rowText, RequestTag } from './adTexts'
import type { AdAction } from './AdActionDialog'
import { WantedPlayers } from './WantedPlayers'

interface Props {
  ad: AdDetail
  selectedId: number | undefined
  onSelect: (rowId: number) => void
  onAction: (action: AdAction) => void
}

/** İlan ayrıntısında, ilanın sahibi olmayan oyuncunun gördükleri (FR-51, FR-53, FR-54). */
export function JoinerSection({ ad, selectedId, onSelect, onAction }: Props) {
  const request = ad.myRequest
  return (
    <>
      <h2 className="section-title">Aranan oyuncular</h2>
      <WantedPlayers
        rows={ad.positions}
        own={false}
        selectedId={selectedId}
        onSelect={request === null ? onSelect : undefined}
      />
      {request === null ? <BeforeRequest lastHour={ad.lastHour} /> : <Request ad={ad} request={request} onAction={onAction} />}
    </>
  )
}

function BeforeRequest({ lastHour }: { lastHour: boolean }) {
  return (
    <>
      {lastHour && (
        <p className="info-box icon-info-box" data-testid="last-hour">
          <TriangleAlert size={18} aria-hidden />
          <span>
            <strong>Maça 1 saatten az kaldı.</strong> İsteğin kabul edilirse katılımdan vazgeçemezsin.
          </span>
        </p>
      )}
      <p className="info-box ad-share-info">
        Ücreti sahada ilan sahibine ödersin; uygulama tahsil etmez. İsteğin kabul edilirse birbirinizin telefonunu
        görürsünüz.
      </p>
    </>
  )
}

function Request({ ad, request, onAction }: { ad: AdDetail; request: MyJoinRequest; onAction: Props['onAction'] }) {
  const { text, action, note } = stateOf(ad, request)
  return (
    <>
      <h2 className="section-title">İsteğin</h2>
      <div className="card" data-testid="my-request">
        <div className="ad-request-state">
          <RequestTag status={request.status} matchCancelled={request.matchCancelled} />
          <p>{text}</p>
        </div>
        {action && (
          <DangerRow
            icon={X}
            label={action === 'withdraw' ? 'İsteği geri çek' : 'Katılımdan vazgeç'}
            onClick={() => onAction({ kind: action })}
            testId={action}
          />
        )}
      </div>
      {note !== undefined && (
        <p className="ad-note" data-testid="request-note">
          {note}
        </p>
      )}
      {request.ownerPhone !== null && (
        <>
          <h2 className="section-title">İlan sahibi</h2>
          <div className="card">
            <PersonRow
              name={ad.ownerName}
              phone={request.ownerPhone}
              action={
                <a href={`tel:${request.ownerPhone}`} className="person-button" aria-label="Ara">
                  <Phone size={20} aria-hidden />
                </a>
              }
              testId="owner"
            />
          </div>
        </>
      )}
    </>
  )
}

interface RequestState {
  text: string
  action?: 'withdraw' | 'leave'
  note?: string
}

/** İsteğin durumunun yazısı, yapılabilen işlem ve altındaki not. */
function stateOf(ad: AdDetail, { status, positionId, createdAt, matchCancelled }: MyJoinRequest): RequestState {
  const row = ad.positions.find(({ id }) => id === positionId)!
  if (status === 'PENDING') {
    const sentAt = dateAt(turkeyDay(createdAt), turkeyToday())
    return { text: `${rowText(row)} satırı için ${sentAt} gönderdin.`, action: 'withdraw' }
  }
  if (status !== 'ACCEPTED') return { text: 'Bu ilana yeniden istek gönderemezsin.' }
  if (matchCancelled) return { text: 'Rezervasyon iptal edildiği için ilan kapandı.' }
  if (ad.ended) return { text: `${rowText(row)} olarak maça katıldın.` }
  const text = `${rowText(row)} olarak maça katılıyorsun.`
  if (ad.started) return { text, note: 'Maç oynanıyor, artık vazgeçemezsin.' }
  if (ad.lastHour) return { text, note: 'Maça 1 saatten az kaldığı için vazgeçemezsin.' }
  return { text, action: 'leave', note: 'Maça 1 saat kalana kadar vazgeçebilirsin.' }
}
