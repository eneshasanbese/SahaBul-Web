import { useEffect } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { loadMyBusiness, type MyBusiness } from '../../api/myBusiness'
import { loadProvinces } from '../../api/provinces'
import { useLiveLoad } from '../../api/useLiveLoad'
import { ErrorView } from '../../components/ErrorView'
import { InfoCard } from '../../components/InfoCard'
import { PageHeader } from '../../components/PageHeader'
import { Skeleton } from '../../components/Skeleton'
import { Tag } from '../../components/Tag'
import { phoneText } from '../../format/formats'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { useSession } from '../../session/SessionProvider'
import { BusinessForm } from './BusinessForm'
import './business.css'

/** Ekran 16: İşletmem. Onaydan önce başvuru, onaydan sonra işletme bilgileri. İki adres aynı sayfayı açar. */
export function BusinessPage() {
  const { user, markApproved } = useSession()
  const navigate = useNavigate()
  const location = useLocation()
  const approvedOwner = user?.businessApproved === true
  const page = useLiveLoad('my-business', async () => {
    const [business, provinces] = await Promise.all([loadMyBusiness(), loadProvinces()])
    return { business, provinces }
  })
  const { load } = page
  useOnReturn(page.refresh)

  // Başvuru bu arada onaylandıysa oturum onaylı sahibinki olur; sayfanın yerine Takvim açılır
  const justApproved = load.status === 'ready' && load.data.business?.status === 'APPROVED' && !approvedOwner
  useEffect(() => {
    if (justApproved) markApproved()
  }, [justApproved, markApproved])

  // Sayfa adresi yazılarak açıldıysa geri gidilecek sayfa yoktur
  const goBack = () => void (location.key === 'default' ? navigate(paths.account) : navigate(-1))

  return (
    <div className="my-business">
      <PageHeader title="İşletmem" onBack={approvedOwner ? goBack : undefined} />
      {load.status === 'error' ? (
        <ErrorView error={load.error} onRetry={page.reload} />
      ) : load.status === 'loading' || justApproved ? (
        <Skeleton height={480} />
      ) : load.data.business?.status === 'PENDING' ? (
        <PendingApplication business={load.data.business} />
      ) : (
        <BusinessForm
          // Durum değişince form baştan kurulur
          key={load.data.business?.status ?? 'NEW'}
          saved={load.data.business}
          provinces={load.data.provinces}
          onSaved={(business) => page.setData((data) => ({ ...data, business }))}
          onOutdated={page.afterChange}
        />
      )}
    </div>
  )
}

/** İncelenen başvuru değiştirilemez (FR-12). */
function PendingApplication({ business }: { business: MyBusiness }) {
  return (
    <div className="my-business-columns">
      <section className="card my-business-status" data-testid="application-status">
        <Tag tone="neutral">İnceleniyor</Tag>
        <p>Başvurun yöneticinin kararını bekliyor. Sonuç bildirimle gelir.</p>
      </section>
      <section className="my-business-application">
        <h2 className="section-title">Başvurun</h2>
        <InfoCard
          items={[
            { name: 'name', label: 'İşletme adı', value: business.name },
            { name: 'phone', label: 'Telefon', value: phoneText(business.phone) },
            { name: 'place', label: 'İl / ilçe', value: `${business.provinceName} / ${business.districtName}` },
            { name: 'address', label: 'Açık adres', value: business.address },
            { name: 'taxNumber', label: 'Vergi numarası', value: business.taxNumber },
          ]}
        />
      </section>
    </div>
  )
}
