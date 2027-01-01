import { SearchX, UserPlus, Users } from 'lucide-react'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import type { AdCardData, JoinRequestCardData } from '../../api/ads'
import { loadProvinces } from '../../api/provinces'
import { useLoad } from '../../api/useLoad'
import { usePagedList } from '../../api/usePagedList'
import { FilterButton, FilterChips, FilterLayout } from '../../components/filters'
import { PagedList } from '../../components/PagedList'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { Tabs } from '../../components/Tabs'
import { useWideScreen } from '../../components/useWideScreen'
import { countText } from '../../format/formats'
import { useOnReturn } from '../../routing/useOnReturn'
import { AdCard, RequestCard } from './AdCard'
import { chipsOf, readFilter, toParams, type AdFilter } from './adFilter'
import { AdFilterForm } from './AdFilterForm'
import './ads.css'

const tabs = [
  { value: 'all' as const, label: 'Tüm ilanlar' },
  { value: 'mine' as const, label: 'İlanlarım' },
  { value: 'requests' as const, label: 'İsteklerim' },
]

/** Ekran 13: İlanlar. Seçili sekme ve filtreler adreste durur; yenileyince ve geri dönünce kaybolmaz. */
export function AdsPage() {
  const [params, setParams] = useSearchParams()
  const tab = tabs.find(({ value }) => value === params.get('tab'))?.value ?? 'all'

  const changeTab = (value: typeof tab) => {
    const next = new URLSearchParams(params)
    if (value === 'all') next.delete('tab')
    else next.set('tab', value)
    setParams(next, { replace: true })
  }

  return (
    <div className="ads-page">
      <h1 className="page-title">İlanlar</h1>
      <Tabs label="İlanlar" tabs={tabs} value={tab} onChange={changeTab} />
      {tab === 'all' && <AllAds />}
      {tab === 'mine' && <MyAds />}
      {tab === 'requests' && <MyRequests />}
    </div>
  )
}

/** Katılınabilecek ilanlar, maçı en yakın olan üstte (FR-50). */
function AllAds() {
  const [params, setParams] = useSearchParams()
  const filter = readFilter(params)
  const [filterOpen, setFilterOpen] = useState(false)
  const wide = useWideScreen()
  const provinces = useLoad('provinces', loadProvinces)
  const ads = usePagedList<AdCardData>('/api/ads', { ...filter })
  useOnReturn(() => void ads.refresh())

  const apply = (newFilter: AdFilter) => {
    const next = toParams(newFilter)
    setFilterOpen(false)
    if (next.toString() === toParams(filter).toString()) void ads.reload()
    else setParams(next, { replace: true })
  }

  const chips = chipsOf(filter, provinces.load.status === 'ready' ? provinces.load.data : [])
  const filtered = chips.length > 0
  const totalItems = ads.load.status === 'ready' ? ads.load.data.totalItems : 0
  return (
    <FilterLayout
      form={
        <AdFilterForm
          // Etiketle kaldırılan filtre formda da kalkar
          key={JSON.stringify(filter)}
          filter={filter}
          provinces={provinces.load}
          onReloadProvinces={provinces.reload}
          onApply={apply}
        />
      }
      wide={wide}
      open={filterOpen}
      onClose={() => setFilterOpen(false)}
    >
      {(!wide || totalItems > 0) && (
        <div className="ads-bar">
          <p role="status" data-testid="result-count">
            {totalItems > 0 && `${countText(totalItems)} ${filtered ? 'ilan bulundu' : 'açık ilan'}`}
          </p>
          {!wide && <FilterButton count={chips.length} onClick={() => setFilterOpen(true)} />}
        </div>
      )}
      <FilterChips chips={chips} onApply={apply} />
      <PagedList
        list={ads}
        skeleton={<CardSkeletons />}
        empty={
          filtered ? (
            <StatusView
              testId="empty"
              icon={SearchX}
              title="Uygun ilan bulunamadı"
              text="Filtreleri değiştirip yeniden dene."
            />
          ) : (
            <StatusView
              testId="empty"
              icon={Users}
              title="Şu an açık ilan yok"
              text="Yeni ilanlar açıldıkça burada görünür."
            />
          )
        }
      >
        {(ad) => <AdCard ad={ad} />}
      </PagedList>
    </FilterLayout>
  )
}

/** Kişinin açtığı ilanlar (FR-73). */
function MyAds() {
  const ads = usePagedList<AdCardData>('/api/ads/mine')
  useOnReturn(() => void ads.refresh())
  return (
    <PagedList
      list={ads}
      skeleton={<CardSkeletons />}
      empty={
        <StatusView
          testId="empty"
          icon={Users}
          title="Henüz ilan açmadın"
          text="Kesinleşmiş bir rezervasyonun ayrıntısından oyuncu arayabilirsin."
        />
      }
    >
      {(ad) => <AdCard ad={ad} own />}
    </PagedList>
  )
}

/** Kişinin gönderdiği katılma istekleri (FR-73). */
function MyRequests() {
  const requests = usePagedList<JoinRequestCardData>('/api/join-requests')
  useOnReturn(() => void requests.refresh())
  return (
    <PagedList
      list={requests}
      skeleton={<CardSkeletons />}
      empty={
        <StatusView
          testId="empty"
          icon={UserPlus}
          title="Henüz istek göndermedin"
          text="Tüm ilanlar'dan bir maça katılma isteği gönderebilirsin."
        />
      }
    >
      {(request) => <RequestCard request={request} />}
    </PagedList>
  )
}

function CardSkeletons() {
  return Array.from({ length: 4 }, (_, index) => <Skeleton key={index} height={150} />)
}
