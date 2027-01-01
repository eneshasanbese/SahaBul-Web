import { Flag, SearchX } from 'lucide-react'
import { useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import {
  rejectComplaint,
  removeContent,
  type ComplaintCardData,
  type ComplaintDetail,
  type ComplaintType,
} from '../../api/complaints'
import { hasCode } from '../../api/errors'
import { usePagedList } from '../../api/usePagedList'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { SegmentedPicker } from '../../components/fields'
import { useMenuBadges } from '../../components/MenuBadgeProvider'
import { PagedList } from '../../components/PagedList'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { Tabs } from '../../components/Tabs'
import { removalText, removedText, removeLabels, typeTexts } from '../../format/complaintTexts'
import { countText } from '../../format/formats'
import { useOnReturn } from '../../routing/useOnReturn'
import { ComplaintCard } from './ComplaintCard'
import { ComplaintDialog } from './ComplaintDialog'
import './complaints.css'

type ComplaintTab = 'pending' | 'resolved'
type TypeFilter = 'ALL' | ComplaintType

const tabs: { value: ComplaintTab; label: string }[] = [
  { value: 'pending', label: 'Bekleyen' },
  { value: 'resolved', label: 'Sonuçlanan' },
]

const typeFilters: { value: TypeFilter; label: string }[] = [
  { value: 'ALL', label: 'Bütün türler' },
  { value: 'REVIEW', label: typeTexts.REVIEW },
  { value: 'REPLY', label: typeTexts.REPLY },
  { value: 'AD', label: typeTexts.AD },
]

type OpenDialog = { kind: 'detail'; complaint: ComplaintCardData } | { kind: 'remove'; complaint: ComplaintDetail }

/** Başka yönetici önce davrandı. */
const ALREADY_RESOLVED = 'COMPLAINT_ALREADY_RESOLVED'

/** Ekran 24: Şikâyetler (FR-63). Seçili sekme ve tür adreste durur; yenileyince kaybolmaz. */
export function ComplaintsPage() {
  const [params, setParams] = useSearchParams()
  const tab: ComplaintTab = params.get('tab') === 'resolved' ? 'resolved' : 'pending'
  const type = typeFilters.find(({ value }) => value === params.get('type'))?.value ?? 'ALL'
  const filtered = type !== 'ALL'
  const complaints = usePagedList<ComplaintCardData>('/api/admin/complaints', {
    status: tab === 'pending' ? 'PENDING' : 'RESOLVED',
    type: filtered ? type : null,
  })
  const { refresh: refreshBadges } = useMenuBadges()
  const { showInfo } = useStrip()
  const [dialog, setDialog] = useState<OpenDialog | null>(null)
  /** Cevabı gelmeyen işlem kaydedilmiş olabilir. */
  const failed = useRef(false)
  useOnReturn(() => void complaints.refresh())

  const setParam = (name: string, value: string | null) => {
    const next = new URLSearchParams(params)
    if (value === null) next.delete(name)
    else next.set(name, value)
    setParams(next, { replace: true })
  }

  /** Artık beklemeyen şikâyetlerin kartlarını kaldırır. */
  const removeCards = (ids: number[]) => {
    setDialog(null)
    complaints.remove(...ids)
    refreshBadges()
  }

  const closeDialog = () => {
    setDialog(null)
    if (!failed.current) return
    void complaints.refresh()
    refreshBadges()
  }

  /** `request`, kapanan şikâyetleri ve şeritte yazacak metni döndürür. */
  const decide = async (id: number, request: () => Promise<{ closedIds: number[]; text: string }>) => {
    let done = { closedIds: [id], text: 'Bu şikâyet zaten sonuçlanmış.' }
    try {
      done = await request()
    } catch (error) {
      if (!hasCode(error, ALREADY_RESOLVED)) {
        failed.current = true
        throw error
      }
    }
    removeCards(done.closedIds)
    showInfo(done.text)
  }

  const reject = (id: number) =>
    decide(id, async () => {
      await rejectComplaint(id)
      return { closedIds: [id], text: 'Şikâyet reddedildi.' }
    })

  const remove = ({ id, type: contentType }: ComplaintDetail) =>
    decide(id, async () => {
      const closedIds = await removeContent(id)
      return { closedIds, text: removedText(contentType, closedIds.length) }
    })

  const totalItems = complaints.load.status === 'ready' ? complaints.load.data.totalItems : 0
  const counted = filtered ? 'şikâyet bulundu' : tab === 'pending' ? 'bekleyen şikâyet' : 'sonuçlanan şikâyet'
  return (
    <div className="complaints-page">
      <h1 className="page-title">Şikâyetler</h1>
      <Tabs
        label="Şikâyetler"
        tabs={tabs}
        value={tab}
        onChange={(value) => value !== tab && setParam('tab', value === 'pending' ? null : value)}
      />
      <div className="complaints-filter">
        <p role="status" data-testid="result-count">
          {totalItems > 0 && `${countText(totalItems)} ${counted}`}
        </p>
        <SegmentedPicker
          name="type"
          label="Türe göre filtrele"
          options={typeFilters}
          value={type}
          onChange={(value) => setParam('type', value === 'ALL' ? null : value)}
        />
      </div>
      <PagedList
        list={complaints}
        skeleton={Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} height={134} />
        ))}
        empty={<EmptyList tab={tab} filtered={filtered} />}
      >
        {(complaint) => (
          <ComplaintCard
            complaint={complaint}
            onClick={() => {
              failed.current = false
              setDialog({ kind: 'detail', complaint })
            }}
          />
        )}
      </PagedList>
      {dialog?.kind === 'detail' && (
        <ComplaintDialog
          complaint={dialog.complaint}
          onReject={() => reject(dialog.complaint.id)}
          onRemove={(complaint) => setDialog({ kind: 'remove', complaint })}
          onClose={(resolved) => (resolved ? removeCards([dialog.complaint.id]) : closeDialog())}
        />
      )}
      {dialog?.kind === 'remove' && (
        <ConfirmDialog
          title={`${typeTexts[dialog.complaint.type]} kaldırılsın mı?`}
          text={removalText(dialog.complaint)}
          confirmLabel={removeLabels[dialog.complaint.type]}
          cancelLabel="Vazgeç"
          onConfirm={() => remove(dialog.complaint)}
          onCancel={closeDialog}
        />
      )}
    </div>
  )
}

function EmptyList({ tab, filtered }: { tab: ComplaintTab; filtered: boolean }) {
  if (filtered) {
    return (
      <StatusView
        testId="empty"
        icon={SearchX}
        title="Uygun şikâyet bulunamadı"
        text="Filtreyi değiştirip yeniden dene."
      />
    )
  }
  return tab === 'pending' ? (
    <StatusView testId="empty" icon={Flag} title="Bekleyen şikâyet yok" text="Yeni şikâyetler burada görünür." />
  ) : (
    <StatusView
      testId="empty"
      icon={Flag}
      title="Henüz sonuçlanan şikâyet yok"
      text="Kapattığın şikâyetler burada görünür."
    />
  )
}
