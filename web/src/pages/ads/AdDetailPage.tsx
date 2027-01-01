import { Users } from 'lucide-react'
import { useState } from 'react'
import { useParams } from 'react-router'
import { changeJoinRequest, loadAd, sendJoinRequest, type AdDetail, type AdRow } from '../../api/ads'
import { ApiError, hasCode, isNotFound, type AppError } from '../../api/errors'
import { useLiveLoad } from '../../api/useLiveLoad'
import { Button } from '../../components/Button'
import { ComplainDialog } from '../../components/ComplainDialog'
import { ComplaintFlag } from '../../components/ComplaintFlag'
import { ErrorView } from '../../components/ErrorView'
import { InfoCard, type Info } from '../../components/InfoCard'
import { PageHeader } from '../../components/PageHeader'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { useIsOpen } from '../../components/useIsOpen'
import { dayDate, hourRange } from '../../format/formats'
import { turkeyDay, turkeyHour, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useGoBack } from '../../routing/useGoBack'
import { useOnReturn } from '../../routing/useOnReturn'
import { AdActionDialog, type AdAction } from './AdActionDialog'
import { AdTag, feePerPersonText, rowText } from './adTexts'
import { JoinerSection } from './JoinerSection'
import { OwnerSection, type Answer } from './OwnerSection'
import './ads.css'

/** İsteği bu sırada karşı taraf değiştirdi. */
const CHANGED = 'JOIN_REQUEST_CHANGED'

/** Ekran 14: İlan ayrıntısı. */
export function AdDetailPage() {
  const { adId = '' } = useParams()
  const id = /^[1-9]\d{0,17}$/.test(adId) ? Number(adId) : 0
  const goBack = useGoBack(paths.ads)
  return (
    <div className="ad-page">
      <Ad key={id} id={id} onBack={goBack} />
    </div>
  )
}

function Ad({ id, onBack }: { id: number; onBack: () => void }) {
  const ad = useLiveLoad(`ad ${id}`, () => loadAd(id))
  const [selectedId, setSelectedId] = useState<number>()
  /** Seçilen satır istek gönderilirken doldu; başka satır seçilene kadar. */
  const [justFilled, setJustFilled] = useState(false)
  const [sending, setSending] = useState(false)
  const [answering, setAnswering] = useState<{ id: number; answer: Answer } | null>(null)
  const [action, setAction] = useState<AdAction | null>(null)
  const [complaining, setComplaining] = useState(false)
  const { showInfo, showError } = useStrip()
  const open = useIsOpen()
  useOnReturn(ad.refresh)

  /** Dönen ilanı yazar. Hata `readAgain`'deyse ilanın son hâlini okuyup yazar ve kodu döndürür. */
  const change = async (request: () => Promise<AdDetail>, readAgain: string[]): Promise<string | null> => {
    let result: AdDetail
    let code: string | null = null
    try {
      result = await request()
    } catch (error) {
      if (!(error instanceof ApiError) || !readAgain.includes(error.code)) throw error
      code = error.code
      result = await loadAd(id)
    }
    ad.setData(() => result)
    return code
  }

  const send = async (row: AdRow) => {
    setSending(true)
    try {
      await change(() => sendJoinRequest(id, row.id), ['ALREADY_REQUESTED'])
    } catch (error) {
      if (!open.current) return
      if (isNotFound(error as AppError)) ad.setError(error as AppError)
      else if (hasCode(error, 'POSITION_FULL')) {
        setSelectedId(undefined)
        setJustFilled(true)
        // Yenileme başarısız olsa da satır dolu görünür
        ad.setData((data) => ({
          ...data,
          positions: data.positions.map((old) => (old.id === row.id ? { ...old, openCount: 0 } : old)),
        }))
        ad.refresh()
      } else showError(error as AppError, () => void send(row))
    } finally {
      setSending(false)
    }
  }

  const answer = async (requestId: number, value: Answer) => {
    setAnswering({ id: requestId, answer: value })
    try {
      const code = await change(() => changeJoinRequest(requestId, value), [CHANGED, 'POSITION_FULL'])
      if (code === CHANGED && open.current) showInfo('Bu istek artık cevap beklemiyor.')
    } catch (error) {
      if (open.current) showError(error as AppError, () => void answer(requestId, value))
    } finally {
      setAnswering(null)
    }
  }

  const explainGone = async () => {
    setComplaining(false)
    await ad.afterChange()
    // İlan kişiye artık görünmüyorsa yerinde zaten nedeni yazar
    if (open.current && ad.dataNow() !== null) showInfo('İlan kaldırıldığı için şikâyet edilemez.')
  }

  const { load } = ad
  const header = (
    <PageHeader
      title="İlan"
      onBack={onBack}
      trailing={
        load.status === 'ready' && (
          <ComplaintFlag
            content={load.data}
            label="İlanı şikâyet et"
            size={22}
            name="ad"
            onClick={() => setComplaining(true)}
          />
        )
      }
    />
  )
  if (load.status === 'loading') {
    return (
      <>
        {header}
        <AdSkeleton />
      </>
    )
  }
  if (load.status === 'error') {
    if (isNotFound(load.error)) {
      return (
        <>
          {header}
          <StatusView
            testId="ad-missing"
            icon={Users}
            title="Bu ilan artık yok"
            text="İlan kaldırılmış veya kapanmış olabilir."
          />
        </>
      )
    }
    return (
      <>
        {header}
        <ErrorView error={load.error} onRetry={ad.reload} />
      </>
    )
  }

  const { data } = load
  const canSelect = !data.own && data.myRequest === null
  const selected = canSelect ? data.positions.find((row) => row.id === selectedId && row.openCount > 0) : undefined
  const anyOpen = data.positions.some((row) => row.openCount > 0)
  return (
    <>
      {header}
      <div className="ad-detail" data-testid="ad-detail">
        <div>
          {data.own && <AdTag status={data.status} />}
          <h2 className="ad-title">{data.businessName}</h2>
          <p className="ad-subtitle">
            {data.pitchName} · {data.districtName}, {data.provinceName}
          </p>
        </div>
        <InfoCard items={infoOf(data)} />
        {data.own ? (
          <OwnerSection ad={data} answering={answering} onAnswer={(...args) => void answer(...args)} onAction={setAction} />
        ) : (
          <JoinerSection
            ad={data}
            selectedId={selected?.id}
            onSelect={(rowId) => {
              if (sending) return
              setSelectedId(rowId === selected?.id ? undefined : rowId)
              setJustFilled(false)
            }}
            onAction={setAction}
          />
        )}
      </div>
      {selected !== undefined ? (
        <div className="join-bar" data-testid="selection">
          <p className="join-bar-text">
            <span>{rowText(selected)}</span>
            <strong>{feePerPersonText(selected.feePerPerson)}</strong>
          </p>
          <Button busy={sending} onClick={() => void send(selected)} data-testid="send-request">
            İstek gönder
          </Button>
        </div>
      ) : (
        canSelect &&
        justFilled && (
          <div className="join-bar" role="alert">
            <p className="field-error" data-testid="send-error">
              Bu yer az önce doldu. {anyOpen ? 'Başka bir satır seç.' : 'Başka boş yer yok.'}
            </p>
          </div>
        )
      )}
      {action !== null && (
        <AdActionDialog
          ad={data}
          action={action}
          onConfirm={async (request) => {
            await change(request, [CHANGED, 'BOOKING_ALREADY_CANCELLED'])
            setAction(null)
          }}
          onClose={(failed) => {
            setAction(null)
            // Bağlantı koptuğunda işlem gerçekleşmiş olabilir
            if (failed) ad.refresh()
          }}
        />
      )}
      {complaining && (
        <ComplainDialog
          type="AD"
          contentId={id}
          onSent={() => {
            setComplaining(false)
            ad.setData((old) => ({ ...old, complainable: false, complained: true }))
          }}
          onGone={() => void explainGone()}
          onClose={(failed) => {
            setComplaining(false)
            if (failed) ad.refresh()
          }}
        />
      )}
    </>
  )
}

function infoOf({ startsAt, own, ownerName, note }: AdDetail): Info[] {
  const day = turkeyDay(startsAt)
  const today = day === turkeyToday() ? 'Bugün, ' : ''
  const items: Info[] = [
    { name: 'time', label: 'Tarih ve saat', value: `${today}${dayDate(day)} · ${hourRange(turkeyHour(startsAt))}` },
  ]
  if (!own) items.push({ name: 'owner', label: 'İlanı açan', value: ownerName })
  if (note !== null) items.push({ name: 'note', label: 'Not', value: note, freeText: true })
  return items
}

function AdSkeleton() {
  return (
    <div className="ad-detail" role="status" aria-label="Yükleniyor">
      <Skeleton height={26} width={210} radius={6} />
      <Skeleton height={14} width={160} radius={5} />
      <Skeleton height={150} />
      <Skeleton height={22} width={140} radius={6} />
      <Skeleton height={174} />
    </div>
  )
}
