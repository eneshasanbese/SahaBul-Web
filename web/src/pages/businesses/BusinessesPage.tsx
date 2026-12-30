import { SearchX, Store } from 'lucide-react'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { approveBusiness, rejectBusiness, type BusinessCardData } from '../../api/businesses'
import { hasCode } from '../../api/errors'
import { usePagedList } from '../../api/usePagedList'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { useMenuBadges } from '../../components/MenuBadgeProvider'
import { PagedList } from '../../components/PagedList'
import { ReasonDialog } from '../../components/ReasonDialog'
import { SearchField } from '../../components/SearchField'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { Tabs } from '../../components/Tabs'
import { useSearchText } from '../../components/useSearchText'
import { countText } from '../../format/formats'
import { useOnReturn } from '../../routing/useOnReturn'
import { BusinessCard } from './BusinessCard'
import { BusinessDialog } from './BusinessDialog'
import { readTab, statusOf, tabs, type BusinessTab } from './businessTabs'
import './businesses.css'

/** `name`, pencere açıldığı andaki addır. */
type OpenDialog = { kind: 'business' | 'approve' | 'reject'; id: number; name: string }

/** Ekran 22: İşletmeler. Seçili sekme ve arama adreste durur; yenileyince ve takvimden dönünce kaybolmaz. */
export function BusinessesPage() {
  const [params, setParams] = useSearchParams()
  const tab = readTab(params)
  const search = tab === 'approved' ? (params.get('search')?.trim() ?? '') : ''
  const businesses = usePagedList<BusinessCardData>('/api/admin/businesses', { status: statusOf[tab], search })
  const { refresh: refreshBadges } = useMenuBadges()
  const { showInfo } = useStrip()
  const [dialog, setDialog] = useState<OpenDialog | null>(null)
  useOnReturn(() => void businesses.refresh())

  const setParam = (name: string, value: string) => {
    const next = new URLSearchParams(params)
    if (value === '') next.delete(name)
    else next.set(name, value)
    setParams(next, { replace: true })
  }

  /** Pencere açıkken başvuru değişmiş, cevabı gelmeyen bir karar da kaydedilmiş olabilir. */
  const closeDialog = () => {
    setDialog(null)
    void businesses.refresh()
    refreshBadges()
  }

  const decide = async (id: number, request: () => Promise<void>, doneText: string) => {
    let text = doneText
    try {
      await request()
    } catch (error) {
      if (!hasCode(error, 'APPLICATION_ALREADY_DECIDED')) throw error
      text = 'Bu başvuru zaten sonuçlanmış.'
    }
    setDialog(null)
    businesses.remove(id)
    refreshBadges()
    showInfo(text)
  }

  const openDialog = ({ kind, id, name }: OpenDialog) => {
    switch (kind) {
      case 'business':
        return (
          <BusinessDialog
            id={id}
            name={name}
            onDecide={(decision, currentName) => setDialog({ kind: decision, id, name: currentName })}
            onClose={closeDialog}
          />
        )
      case 'approve':
        return (
          <ConfirmDialog
            title={`${name} onaylansın mı?`}
            text="Sahibi saha ekleyip rezervasyon almaya başlayabilir. Onay geri alınamaz."
            confirmLabel="Onayla"
            confirmVariant="primary"
            cancelLabel="Vazgeç"
            onConfirm={() => decide(id, () => approveBusiness(id), `${name} onaylandı.`)}
            onCancel={closeDialog}
          />
        )
      case 'reject':
        return (
          <ReasonDialog
            title="Başvuruyu reddet"
            text={name}
            placeholder="Neyi düzeltmesi gerekiyor?"
            info="Gerekçeyi işletme sahibi görür. Başvurusunu düzeltip yeniden gönderebilir."
            confirmLabel="Reddet"
            onConfirm={(reason) => decide(id, () => rejectBusiness(id, reason), `${name} reddedildi.`)}
            onCancel={closeDialog}
          />
        )
    }
  }

  const totalItems = businesses.load.status === 'ready' ? businesses.load.data.totalItems : 0
  return (
    <div className="businesses-page">
      <h1 className="page-title">İşletmeler</h1>
      <Tabs
        label="Başvurular"
        tabs={tabs}
        value={tab}
        onChange={(value) => value !== tab && setParam('tab', value === 'pending' ? '' : value)}
      />
      {tab === 'approved' && <BusinessSearch search={search} onSearch={(text) => setParam('search', text)} />}
      {search !== '' && totalItems > 0 && (
        <p className="search-count" role="status" data-testid="result-count">
          {countText(totalItems)} işletme bulundu
        </p>
      )}
      <PagedList
        list={businesses}
        skeleton={Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} height={88} />
        ))}
        empty={<EmptyList tab={tab} searching={search !== ''} />}
      >
        {(business) => (
          <BusinessCard
            business={business}
            tab={tab}
            onClick={() => setDialog({ kind: 'business', id: business.id, name: business.name })}
          />
        )}
      </PagedList>
      {dialog && openDialog(dialog)}
    </div>
  )
}

function BusinessSearch({ search, onSearch }: { search: string; onSearch: (text: string) => void }) {
  const { text, setText, take } = useSearchText(search, () => onSearch(take()))
  return (
    <form
      role="search"
      className="businesses-search"
      onSubmit={(event) => {
        event.preventDefault()
        if (text.trim() !== search) onSearch(take())
      }}
    >
      <SearchField label="İşletme adı" value={text} onChange={setText} />
    </form>
  )
}

const emptyTexts: Record<BusinessTab, { title: string; text: string }> = {
  pending: { title: 'Bekleyen başvuru yok', text: 'Yeni başvurular burada görünür.' },
  approved: { title: 'Henüz onaylı işletme yok', text: 'Onayladığın işletmeler burada görünür.' },
  rejected: { title: 'Reddedilen başvuru yok', text: 'Reddettiğin başvurular burada görünür.' },
}

function EmptyList({ tab, searching }: { tab: BusinessTab; searching: boolean }) {
  if (searching) {
    return (
      <StatusView testId="empty" icon={SearchX} title="İşletme bulunamadı" text="Adı kontrol edip yeniden ara." />
    )
  }
  return <StatusView testId="empty" icon={Store} {...emptyTexts[tab]} />
}
