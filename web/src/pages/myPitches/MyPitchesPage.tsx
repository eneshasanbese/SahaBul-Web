import { LandPlot, Plus } from 'lucide-react'
import { generatePath, Link } from 'react-router'
import { loadMyPitches } from '../../api/myPitches'
import { useLiveLoad } from '../../api/useLiveLoad'
import { BusinessPitchCard } from '../../components/PitchCard'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { useSession } from '../../session/SessionProvider'
import { PitchErrorView } from '../../components/PitchErrorView'
import '../../components/paged-list.css'
import './my-pitches.css'

/** Ekran 18: Sahalar. Sahip ve çalışan işletmenin sahalarını görür; sahayı yalnız sahip ekler. */
export function MyPitchesPage() {
  const { user } = useSession()
  const isOwner = user?.role === 'OWNER'
  const { load, reload, refresh } = useLiveLoad('my-pitches', loadMyPitches)
  useOnReturn(refresh)

  const content = () => {
    if (load.status === 'error') return <PitchErrorView error={load.error} onRetry={reload} />
    if (load.status === 'loading') {
      return (
        <div className="paged-list" role="status" aria-label="Yükleniyor">
          {Array.from({ length: 3 }, (_, index) => (
            <Skeleton key={index} height={106} />
          ))}
        </div>
      )
    }
    if (load.data.length === 0) {
      return (
        <StatusView
          testId="empty"
          icon={LandPlot}
          title={isOwner ? 'Henüz sahan yok' : 'Henüz saha yok'}
          text={isOwner ? '"Saha ekle" ile ilk sahanı ekle.' : 'İşletme sahibi saha ekleyince burada görünür.'}
        />
      )
    }
    return (
      <ul className="paged-list" data-testid="my-pitches">
        {load.data.map((pitch) => (
          <li key={pitch.id}>
            <BusinessPitchCard pitch={pitch} to={generatePath(paths.editPitch, { pitchId: String(pitch.id) })} />
          </li>
        ))}
      </ul>
    )
  }

  return (
    <div className="my-pitches">
      <header className="my-pitches-header">
        <h1 className="page-title">Sahalar</h1>
        {isOwner && (
          <Link to={paths.newPitch} className="my-pitches-add" data-testid="add-pitch">
            <Plus size={18} aria-hidden />
            Saha ekle
          </Link>
        )}
      </header>
      {content()}
    </div>
  )
}
