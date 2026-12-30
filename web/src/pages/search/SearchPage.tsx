import { Heart, Search, SearchX, SlidersHorizontal, X } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import type { AppError } from '../../api/errors'
import { removeFavorite, type PitchCardData } from '../../api/pitches'
import { loadProvinces } from '../../api/provinces'
import { useLoad } from '../../api/useLoad'
import { usePagedList } from '../../api/usePagedList'
import { Dialog } from '../../components/Dialog'
import { PagedList } from '../../components/PagedList'
import { PitchCard } from '../../components/PitchCard'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { Tabs } from '../../components/Tabs'
import { useWideScreen } from '../../components/useWideScreen'
import { countText, hourText, money, moneyRange } from '../../format/formats'
import { paths } from '../../routing/pages'
import { visitorOf } from '../../routing/visitor'
import { useSession } from '../../session/SessionProvider'
import { FilterForm } from './FilterForm'
import { chipsOf, readFilter, toParams, type PitchFilter } from './pitchFilter'
import './search.css'

const TYPING_DELAY_MS = 400

const tabs = [
  { value: 'all' as const, label: 'Tüm sahalar' },
  { value: 'favorites' as const, label: 'Favorilerim' },
]

/** Ekran 7: Saha arama. Seçili sekme, arama ve filtreler adreste durur; yenileyince ve geri dönünce kaybolmaz. */
export function SearchPage() {
  const { user } = useSession()
  const [params, setParams] = useSearchParams()
  const isPlayer = visitorOf(user) === 'player'
  const tab = isPlayer && params.get('tab') === 'favorites' ? 'favorites' : 'all'

  const changeTab = (value: typeof tab) => {
    const next = new URLSearchParams(params)
    if (value === 'favorites') next.set('tab', value)
    else next.delete('tab')
    setParams(next, { replace: true })
  }

  return (
    <div className="search-page">
      <h1 className="page-title">Sahalar</h1>
      {isPlayer && <Tabs label="Sahalar" tabs={tabs} value={tab} onChange={changeTab} />}
      {tab === 'favorites' ? <Favorites /> : <AllPitches />}
    </div>
  )
}

function AllPitches() {
  const [params, setParams] = useSearchParams()
  const filter = readFilter(params)
  const search = params.get('search')?.trim() ?? ''
  const [text, setText] = useState(search)
  const [filterOpen, setFilterOpen] = useState(false)
  const wide = useWideScreen()
  const provinces = useLoad('provinces', loadProvinces)
  const pitches = usePagedList<PitchCardData>('/api/pitches', { search, ...filter })
  const appliedSearch = useRef(search)

  const apply = (newFilter: PitchFilter) => {
    const newSearch = text.trim()
    const next = toParams(newFilter, newSearch)
    appliedSearch.current = newSearch
    setFilterOpen(false)
    if (next.toString() === toParams(filter, search).toString()) void pitches.reload()
    else setParams(next, { replace: true })
  }

  // Zamanlayıcı, yazmaya başlandıktan sonra değişen filtreyi de görsün
  const applyText = useRef(() => {})
  applyText.current = () => apply(filter)

  useEffect(() => {
    if (text.trim() === appliedSearch.current) return
    const timer = setTimeout(() => {
      // Bu sırada filtre uygulandıysa metin onunla birlikte gitti
      if (text.trim() !== appliedSearch.current) applyText.current()
    }, TYPING_DELAY_MS)
    return () => clearTimeout(timer)
  }, [text])

  // Adres dışarıdan değişti (ör. menüden Sahalar'a basıldı)
  useEffect(() => {
    if (search === appliedSearch.current) return
    appliedSearch.current = search
    setText(search)
  }, [search])

  const chips = chipsOf(filter, provinces.load.status === 'ready' ? provinces.load.data : [])
  const totalItems = pitches.load.status === 'ready' ? pitches.load.data.totalItems : 0
  const form = (
    <FilterForm
      // Etiketle kaldırılan filtre formda da kalkar
      key={JSON.stringify(filter)}
      filter={filter}
      provinces={provinces.load}
      onReloadProvinces={provinces.reload}
      onApply={apply}
    />
  )

  return (
    <div className="search-layout">
      {wide && (
        <aside className="filter-panel" aria-label="Filtrele">
          <h2>Filtrele</h2>
          {form}
        </aside>
      )}
      <div className="search-results">
        <form
          className="search-bar"
          role="search"
          onSubmit={(event) => {
            event.preventDefault()
            if (text.trim() !== search) apply(filter)
          }}
        >
          <div className="search-box">
            <Search size={18} aria-hidden />
            <input
              type="search"
              enterKeyHint="search"
              placeholder="Saha veya işletme adı"
              aria-label="Saha veya işletme adı"
              value={text}
              onChange={(event) => setText(event.target.value)}
              data-testid="search"
            />
          </div>
          {!wide && (
            <button
              type="button"
              className="filter-button"
              onClick={() => setFilterOpen(true)}
              aria-label={chips.length === 0 ? 'Filtrele' : `Filtrele, ${chips.length} filtre seçili`}
              data-testid="open-filter"
            >
              <SlidersHorizontal size={20} aria-hidden />
              {chips.length > 0 && <span className="filter-count">{chips.length}</span>}
            </button>
          )}
        </form>
        {chips.length > 0 && (
          <div className="filter-chips">
            {chips.map((chip) => (
              <button
                key={chip.name}
                type="button"
                className="filter-chip"
                onClick={() => apply(chip.rest)}
                aria-label={`${chip.text} filtresini kaldır`}
                data-testid={`chip-${chip.name}`}
              >
                <span>{chip.text}</span>
                <X size={14} aria-hidden />
              </button>
            ))}
          </div>
        )}
        {(chips.length > 0 || search !== '') && totalItems > 0 && (
          <p className="search-count" role="status" data-testid="result-count">
            {countText(totalItems)} saha bulundu
          </p>
        )}
        <PagedList
          list={pitches}
          skeleton={<CardSkeletons />}
          empty={
            <StatusView
              testId="empty"
              icon={SearchX}
              title="Uygun saha bulunamadı"
              text="Aramayı veya filtreleri değiştirip yeniden dene."
            />
          }
        >
          {(pitch) => <PitchCard pitch={pitch} price={priceOf(pitch, filter.hour)} to={pitchPath(pitch.id, filter)} />}
        </PagedList>
      </div>
      {!wide && filterOpen && (
        <Dialog title="Filtrele" onClose={() => setFilterOpen(false)} testId="filter-dialog">
          {form}
        </Dialog>
      )}
    </div>
  )
}

/** Favoriler, son eklenen üstte (FR-24). */
function Favorites() {
  const favorites = usePagedList<PitchCardData>('/api/favorites')
  const { showError } = useStrip()

  /** Kart cevap beklenmeden kalkar; istek başarısızsa eski yerine döner. */
  const remove = async (id: number) => {
    favorites.hide(id)
    try {
      await removeFavorite(id)
      favorites.remove(id)
    } catch (error) {
      showError(error as AppError, () => void remove(id))
    }
    favorites.unhide(id)
  }

  return (
    <PagedList
      list={favorites}
      skeleton={<CardSkeletons />}
      empty={
        <StatusView
          testId="empty"
          icon={Heart}
          title="Henüz favori sahan yok"
          text="Saha sayfasındaki kalp simgesiyle sahayı buraya eklersin."
        />
      }
    >
      {(pitch) => (
        <PitchCard
          pitch={pitch}
          price={priceOf(pitch, null)}
          to={pitchPath(pitch.id)}
          onRemoveFavorite={() => void remove(pitch.id)}
        />
      )}
    </PagedList>
  )
}

function CardSkeletons() {
  return Array.from({ length: 4 }, (_, index) => <Skeleton key={index} height={104} />)
}

/** Seçili tarih ve saat sahanın sayfasına geçer. */
function pitchPath(id: number, filter?: PitchFilter): string {
  const path = `${paths.pitches}/${id}`
  if (!filter || filter.date === null || filter.hour === null) return path
  return `${path}?date=${filter.date}&hour=${filter.hour}`
}

/** Seçili saatin fiyatı; saat seçili değilse sahanın fiyat aralığı. */
function priceOf(pitch: PitchCardData, hour: number | null): string | null {
  if (hour !== null && pitch.slotPrice !== null) return `${hourText(hour)} · ${money(pitch.slotPrice)}`
  if (pitch.lowestPrice === null || pitch.highestPrice === null) return null
  return moneyRange(pitch.lowestPrice, pitch.highestPrice)
}
