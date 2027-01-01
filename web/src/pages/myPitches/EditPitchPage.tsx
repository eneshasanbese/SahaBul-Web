import { Star } from 'lucide-react'
import { generatePath, useParams, useSearchParams } from 'react-router'
import { hasCode } from '../../api/errors'
import { loadMyPitch, updatePitch, type MyPitch } from '../../api/myPitches'
import { useLiveLoad } from '../../api/useLiveLoad'
import { PageHeader } from '../../components/PageHeader'
import { RowCard, RowLink } from '../../components/RowCard'
import { Skeleton } from '../../components/Skeleton'
import { useStrip } from '../../components/StripProvider'
import { Tabs } from '../../components/Tabs'
import { countText, ratingText } from '../../format/formats'
import { paths } from '../../routing/pages'
import { useGoBack } from '../../routing/useGoBack'
import { useOnReturn } from '../../routing/useOnReturn'
import { useSession } from '../../session/SessionProvider'
import { HoursTab } from './HoursTab'
import { PitchErrorView } from '../../components/PitchErrorView'
import { PitchForm } from './PitchForm'
import { PitchPhotos } from './PitchPhotos'
import { PricesTab } from './PricesTab'
import { PublishCard } from './PublishCard'
import { usePitchPhotos } from './usePitchPhotos'
import './my-pitches.css'

const infoTab = { value: 'info', label: 'Bilgiler' }
const hoursTab = { value: 'hours', label: 'Çalışma saatleri' }
const pricesTab = { value: 'prices', label: 'Fiyatlar' }

/** Ekran 19: Saha düzenle. Seçili sekme adreste durur. */
export function EditPitchPage() {
  const { pitchId = '' } = useParams()
  const id = /^[1-9]\d{0,17}$/.test(pitchId) ? Number(pitchId) : 0
  return <EditPitch key={id} id={id} />
}

function EditPitch({ id }: { id: number }) {
  const { user } = useSession()
  const isOwner = user?.role === 'OWNER'
  const page = useLiveLoad(`my-pitch ${id}`, () => loadMyPitch(id))
  const { load } = page
  const photos = usePitchPhotos(id, page)
  const goBack = useGoBack(paths.myPitches)
  const [params, setParams] = useSearchParams()
  useOnReturn(page.refresh)

  // Fiyatları yalnız sahip görür (FR-17); tanınmayan sekmenin yerine Bilgiler açılır
  const tabs = isOwner ? [infoTab, hoursTab, pricesTab] : [infoTab, hoursTab]
  const tab = tabs.find(({ value }) => value === params.get('tab')) ?? infoTab
  const save = (pitch: MyPitch) => page.setData(() => pitch)

  const content = (pitch: MyPitch) => {
    if (tab === hoursTab) return <HoursTab pitchId={id} onSaved={page.refresh} onSuspended={page.setError} />
    if (tab === pricesTab) return <PricesTab pitch={pitch} onSaved={save} />
    return (
      <div className="pitch-edit-columns">
        <div className="pitch-edit-side">
          {isOwner && <PublishCard pitch={pitch} onSaved={save} />}
          <RowCard>
            <RowLink
              icon={Star}
              label="Yorumlar"
              value={ratingOf(pitch)}
              to={generatePath(paths.pitchReviews, { pitchId: String(id) })}
              testId="reviews"
            />
          </RowCard>
          <PitchPhotos photoIds={pitch.photoIds} photos={photos} />
        </div>
        <InfoForm pitch={pitch} onSaved={save} onSuspended={page.setError} />
      </div>
    )
  }

  return (
    <div className="my-pitches">
      <PageHeader title={load.status === 'ready' ? load.data.name : 'Saha düzenle'} onBack={goBack} />
      {load.status === 'error' ? (
        <PitchErrorView error={load.error} onRetry={page.reload} />
      ) : (
        <>
          <Tabs
            label="Saha bilgileri"
            tabs={tabs}
            value={tab.value}
            onChange={(value) =>
              value !== tab.value && setParams(value === 'info' ? {} : { tab: value }, { replace: true })
            }
          />
          {load.status === 'loading' ? <Skeleton height={480} /> : content(load.data)}
        </>
      )}
    </div>
  )
}

interface InfoFormProps {
  pitch: MyPitch
  onSaved: (pitch: MyPitch) => void
  onSuspended: ReturnType<typeof useLiveLoad<MyPitch>>['setError']
}

function InfoForm({ pitch, onSaved, onSuspended }: InfoFormProps) {
  const { showInfo } = useStrip()
  return (
    <PitchForm
      saved={pitch}
      submitLabel="Kaydet"
      leaveText="Bilgilerde yaptığın değişiklik silinir."
      request={(info) => updatePitch(pitch.id, info)}
      onSaved={(result) => {
        onSaved(result)
        showInfo('Değişiklikler kaydedildi.')
      }}
      onError={(error) => {
        if (!hasCode(error, 'OWNER_SUSPENDED')) return false
        onSuspended(error)
        return true
      }}
    />
  )
}

function ratingOf({ averageRating, reviewCount }: MyPitch): string {
  return averageRating === null ? 'Henüz puan yok' : `${ratingText(averageRating)} · ${countText(reviewCount)} yorum`
}
