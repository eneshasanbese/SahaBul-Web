import { ChevronLeft, Heart, LandPlot } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router'
import { holdSlot, releaseHold } from '../../api/bookings'
import { ApiError, isNotFound, type AppError } from '../../api/errors'
import { addFavorite, loadPitch, loadSlots, removeFavorite, type Slot } from '../../api/pitches'
import { useLiveLoad } from '../../api/useLiveLoad'
import { ErrorView } from '../../components/ErrorView'
import { PhotoView } from '../../components/PhotoView'
import { RatingSummary, ReviewCard } from '../../components/ReviewCard'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { useStrip } from '../../components/StripProvider'
import { countText } from '../../format/formats'
import { isDay, turkeyDay, turkeyHour, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { useRememberedScroll } from '../../routing/useRememberedScroll'
import { visitorOf } from '../../routing/visitor'
import { useSession } from '../../session/SessionProvider'
import { LoginDialog } from './LoginDialog'
import { PitchInfo } from './PitchInfo'
import { SelectionBar } from './SelectionBar'
import { SlotPicker } from './SlotPicker'
import './pitch.css'

/** Ayrılamayan saatin seçim çubuğundaki yazısı (FR-27). */
const holdErrors: Record<string, string> = {
  SLOT_TAKEN: 'Bu saat az önce doldu. Başka bir saat seç.',
  SLOT_NOT_BOOKABLE: 'Bu saat artık seçilemez. Başka bir saat seç.',
}

/** Ekran 8: Saha sayfası. Seçili gün ve saat adreste durur; girişten sonra ve yenileyince kaybolmaz. */
export function PitchPage() {
  const { pitchId = '' } = useParams()
  return /^[1-9]\d{0,17}$/.test(pitchId) ? <Pitch key={pitchId} id={Number(pitchId)} /> : <HiddenPitch />
}

function Pitch({ id }: { id: number }) {
  const { user } = useSession()
  const isPlayer = visitorOf(user) === 'player'
  const { showError } = useStrip()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const [holding, setHolding] = useState(false)
  const [holdError, setHoldError] = useState<string>()
  const [askLogin, setAskLogin] = useState(false)

  const date = params.get('date')
  /** Bugün için `null`; adreste gün yazmaz. */
  const day = date !== null && isDay(date) ? date : null
  // Günü bozuk adresteki saat başka günde seçilmesin
  const hour = date === null || day !== null ? readHour(params.get('hour')) : null

  const pitch = useLiveLoad(`pitch ${id}`, () => loadPitch(id))
  const slots = useLiveLoad(`slots ${id} ${day}`, () => loadSlots(id, day))
  useRememberedScroll()

  const slotsNow = slots.load.status === 'ready' ? slots.load.data : null
  const selected = slotsNow?.slots.find((slot) => slot.available && turkeyHour(slot.startsAt) === hour) ?? null
  const selectedNow = useRef(selected)
  selectedNow.current = selected
  const today = useRef(turkeyToday())
  if (slotsNow !== null) today.current = slotsNow.today

  const choose = (newDay: string | null, newHour: number | null) => {
    const next = new URLSearchParams()
    if (newDay !== null) next.set('date', newDay)
    if (newHour !== null) next.set('hour', String(newHour))
    setParams(next, { replace: true })
  }

  // Dolan veya başlayan saatin seçimi kalkar; saat sonradan boşalırsa kendiliğinden seçilmez
  useEffect(() => {
    if (slotsNow === null || hour === null || selected !== null || holding) return
    setAskLogin(false)
    choose(day, null)
  }, [slotsNow, hour, holding])

  // Eski bir bağlantıdaki geçmiş gün yerine bugün açılır
  useEffect(() => {
    const { load } = slots
    const outOfRange =
      load.status === 'error' && load.error instanceof ApiError && load.error.code === 'DATE_OUT_OF_RANGE'
    if (outOfRange && day !== null) choose(null, null)
  }, [slots.load])

  useOnReturn(() => {
    // Ayırma sürerken kişinin kendi ayırdığı saat dolu görünürdü
    if (holding) return
    if (!favoriteSending.current) pitch.refresh()
    slots.refresh()
  })

  const fail = (error: AppError, onRetry: () => void) => {
    if (isNotFound(error)) pitch.setError(error)
    else showError(error, onRetry)
  }

  const favoriteSending = useRef(false)
  const showFavorite = (favorite: boolean) => pitch.setData((data) => ({ ...data, favorite }))
  const favoriteNow = () => pitch.dataNow()?.favorite ?? false

  /** Kalp hemen değişir. İstekler sırayla gider, son basış kazanır; hatada kalp eski hâline döner. */
  const toggleFavorite = async () => {
    let saved = favoriteNow()
    showFavorite(!saved)
    if (favoriteSending.current) return
    favoriteSending.current = true
    try {
      while (favoriteNow() !== saved) {
        const wanted = favoriteNow()
        await (wanted ? addFavorite(id) : removeFavorite(id))
        saved = wanted
      }
    } catch (error) {
      // O sırada yeniden basılıp vazgeçildiyse yapılamayan iş kalmamıştır
      if (favoriteNow() !== saved) {
        showFavorite(saved)
        fail(error as AppError, () => void toggleFavorite())
      }
    } finally {
      favoriteSending.current = false
    }
  }

  const holdRunning = useRef(false)
  const open = useRef(true)
  useEffect(() => {
    open.current = true
    return () => {
      open.current = false
    }
  }, [])

  const markTaken = (taken: Slot) =>
    slots.setData((data) => ({
      ...data,
      slots: data.slots.map((slot) => (slot.startsAt === taken.startsAt ? { ...slot, available: false } : slot)),
    }))

  const hold = async (slot: Slot) => {
    if (holdRunning.current) return
    holdRunning.current = true
    setHolding(true)
    slots.cancel()
    try {
      const held = await holdSlot(id, slot.startsAt)
      if (open.current) {
        // Ödemeden dönülünce saat seçili gelmez
        markTaken(slot)
        void navigate(`${paths.bookings}/${held.id}/payment`, { state: { hold: held } })
      } else {
        // Kişi beklemeden sayfadan ayrıldı; saat 5 dakika boşuna dolu kalmasın
        releaseHold(held.id).catch(() => {})
      }
      return
    } catch (error) {
      const text = error instanceof ApiError ? holdErrors[error.code] : undefined
      if (text !== undefined) {
        setHoldError(text)
        markTaken(slot)
        slots.refresh()
      } else if (open.current) {
        fail(error as AppError, () => void hold(selectedNow.current ?? slot))
      }
    }
    holdRunning.current = false
    setHolding(false)
  }

  const { load } = pitch
  const notFound = [load, slots.load].some((part) => part.status === 'error' && isNotFound(part.error))
  if (notFound) return <HiddenPitch />
  if (load.status === 'loading') return <PitchSkeleton />
  if (load.status === 'error') {
    const retry = () => {
      pitch.reload()
      slots.refresh()
    }
    return (
      <div className="pitch-status">
        <BackButton />
        <ErrorView error={load.error} onRetry={retry} />
      </div>
    )
  }

  const { data } = load
  const reviewsPath = `${paths.pitches}/${id}/reviews`
  return (
    <div className="pitch-page">
      <div className="pitch-about">
        <PhotoView photoIds={data.photoIds}>
          <BackButton />
          {isPlayer && (
            <button
              type="button"
              className="round-button pitch-favorite"
              onClick={() => void toggleFavorite()}
              aria-label={data.favorite ? 'Favorilerden çıkar' : 'Favorilere ekle'}
              data-testid="favorite"
            >
              <Heart size={20} fill={data.favorite ? 'currentColor' : 'none'} aria-hidden />
            </button>
          )}
        </PhotoView>
        <PitchInfo pitch={data} reviewsPath={reviewsPath} />
      </div>
      <aside className="pitch-booking" aria-label="Saat seç">
        <SlotPicker
          load={slots.load}
          onReload={slots.reload}
          today={today.current}
          day={day ?? today.current}
          onDay={(value) => {
            setHoldError(undefined)
            choose(value === today.current ? null : value, null)
          }}
          selected={selected}
          onSlot={(slot) => {
            setHoldError(undefined)
            choose(day, slot.startsAt === selected?.startsAt ? null : turkeyHour(slot.startsAt))
          }}
          disabled={holding}
        />
        <SelectionBar
          slot={selected}
          error={holdError}
          busy={holding}
          onHold={(slot) => (isPlayer ? void hold(slot) : setAskLogin(true))}
        />
      </aside>
      <section className="pitch-reviews">
        <h2 className="section-title">Yorumlar</h2>
        {data.averageRating === null ? (
          <p className="pitch-note">Henüz yorum yok.</p>
        ) : (
          <>
            <RatingSummary average={data.averageRating} count={data.reviewCount} />
            {data.latestReviews.map((review) => (
              <ReviewCard key={review.id} review={review} today={today.current} />
            ))}
            <Link to={reviewsPath} className="pitch-all-reviews" data-testid="all-reviews">
              Bütün yorumları gör ({countText(data.reviewCount)})
            </Link>
          </>
        )}
      </section>
      {askLogin && selected !== null && (
        <LoginDialog
          returnTo={`${paths.pitches}/${id}?date=${turkeyDay(selected.startsAt)}&hour=${turkeyHour(selected.startsAt)}`}
          onClose={() => setAskLogin(false)}
        />
      )}
    </div>
  )
}

/** Önceki sayfaya döner; sayfa doğrudan bağlantıyla açıldıysa Saha arama'yı açar. */
function BackButton() {
  const navigate = useNavigate()
  const opened = useLocation().key === 'default'
  return (
    <button
      type="button"
      className="round-button pitch-back"
      onClick={() => void (opened ? navigate(paths.pitches) : navigate(-1))}
      aria-label="Geri"
      data-testid="back"
    >
      <ChevronLeft size={20} aria-hidden />
    </button>
  )
}

function HiddenPitch() {
  return (
    <div className="pitch-status">
      <BackButton />
      <StatusView
        testId="pitch-hidden"
        icon={LandPlot}
        title="Saha şu an yayında değil"
        text="Başka bir saha seçebilirsin."
      />
    </div>
  )
}

function PitchSkeleton() {
  return (
    <div className="pitch-page" role="status" aria-label="Yükleniyor" data-testid="pitch-loading">
      <div className="pitch-about">
        <div className="photo-view">
          <BackButton />
        </div>
        <Skeleton height={26} width={190} radius={6} />
        <Skeleton height={14} width={140} radius={5} />
        <Skeleton height={30} width={230} radius={8} />
        <Skeleton height={74} />
        <Skeleton height={74} />
      </div>
    </div>
  )
}

function readHour(text: string | null): number | null {
  return text !== null && /^(1?\d|2[0-3])$/.test(text) ? Number(text) : null
}
