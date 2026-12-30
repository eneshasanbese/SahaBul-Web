import { LandPlot } from 'lucide-react'
import { generatePath } from 'react-router'
import { loadBusiness, type BusinessDetail, type PitchStatus } from '../../api/businesses'
import { shortErrorText } from '../../api/errors'
import { useLoad } from '../../api/useLoad'
import { Button, ButtonLink } from '../../components/Button'
import { Dialog } from '../../components/Dialog'
import { InfoCard } from '../../components/InfoCard'
import { RowCard, TagRow } from '../../components/RowCard'
import { Spinner } from '../../components/Spinner'
import { Tag } from '../../components/Tag'
import { dateAt, phoneText } from '../../format/formats'
import { turkeyDay, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'

interface Props {
  id: number
  /** Bilgiler gelene kadar başlıkta yazan ad. */
  name: string
  /** `name`, işletmenin son adıdır; başvuru yeniden gönderilirken değişmiş olabilir. */
  onDecide: (decision: 'approve' | 'reject', name: string) => void
  onClose: () => void
}

/** İşletmenin bilgileri. İçeriği karttaki değil, başvurunun şu anki durumuna göredir. */
export function BusinessDialog({ id, name, onDecide, onClose }: Props) {
  const { load, reload } = useLoad(`business ${id}`, () => loadBusiness(id))
  return (
    <Dialog title={load.status === 'ready' ? load.data.name : name} onClose={onClose} testId="business-dialog">
      {load.status === 'ready' ? (
        <Content business={load.data} onDecide={(decision) => onDecide(decision, load.data.name)} />
      ) : (
        <div className="business-dialog-wait">
          {load.status === 'loading' ? (
            <Spinner size={22} />
          ) : (
            <p data-testid="business-error">
              {shortErrorText(load.error)}
              <button type="button" className="link-button" onClick={reload}>
                Yeniden dene
              </button>
            </p>
          )}
        </div>
      )}
    </Dialog>
  )
}

interface ContentProps {
  business: BusinessDetail
  onDecide: (decision: 'approve' | 'reject') => void
}

function Content({ business, onDecide }: ContentProps) {
  const { status, submittedAt, decidedAt } = business
  const day = dateAt(turkeyDay(decidedAt ?? submittedAt), turkeyToday())
  switch (status) {
    case 'PENDING':
      return (
        <>
          <Note text={`${dateAt(turkeyDay(submittedAt), turkeyToday())} başvurdu`} />
          <div className="business-parts">
            <Application business={business} />
          </div>
          <div className="business-actions">
            <Button variant="secondary" onClick={() => onDecide('reject')} data-testid="reject">
              Reddet
            </Button>
            <Button variant="secondary" onClick={() => onDecide('approve')} data-testid="approve">
              Onayla
            </Button>
          </div>
        </>
      )
    case 'APPROVED':
      return (
        <>
          <Note text={`${day} onaylandı`} />
          <div className="business-parts">
            <Pitches pitches={business.pitches} />
            <h3 className="section-title">Başvuru bilgileri</h3>
            <Application business={business} />
          </div>
          <div className="business-actions">
            <ButtonLink
              to={generatePath(paths.businessCalendar, { businessId: String(business.id) })}
              data-testid="open-calendar"
            >
              Takvimi aç
            </ButtonLink>
          </div>
        </>
      )
    case 'REJECTED':
      return (
        <>
          <Note text={`${day} reddedildi`} />
          <div className="business-parts">
            <InfoCard
              items={[
                {
                  name: 'rejectionReason',
                  label: 'Ret gerekçesi',
                  value: business.rejectionReason ?? '',
                  freeText: true,
                },
              ]}
            />
            <Application business={business} />
          </div>
        </>
      )
  }
}

function Note({ text }: { text: string }) {
  return (
    <p className="dialog-note" data-testid="business-note">
      {text}
    </p>
  )
}

function Application({ business }: { business: BusinessDetail }) {
  return (
    <InfoCard
      items={[
        { name: 'owner', label: 'Sahibi', value: business.ownerName },
        { name: 'ownerEmail', label: 'Sahibin e-postası', value: business.ownerEmail },
        { name: 'phone', label: 'İşletme telefonu', value: phoneText(business.phone) },
        { name: 'place', label: 'İl / ilçe', value: `${business.provinceName} / ${business.districtName}` },
        { name: 'address', label: 'Açık adres', value: business.address },
        { name: 'taxNumber', label: 'Vergi numarası', value: business.taxNumber },
      ]}
    />
  )
}

function Pitches({ pitches }: Pick<BusinessDetail, 'pitches'>) {
  if (pitches.length === 0) {
    return (
      <>
        <h3 className="section-title">Sahalar</h3>
        <p className="dialog-note" data-testid="no-pitches">
          Henüz saha eklenmemiş.
        </p>
      </>
    )
  }
  return (
    <>
      <h3 className="section-title">Sahalar ({pitches.length})</h3>
      <RowCard>
        {pitches.map(({ id, name, status }) => (
          <TagRow key={id} icon={LandPlot} label={name} tag={pitchTags[status]} testId={`pitch-${id}`} />
        ))}
      </RowCard>
    </>
  )
}

const pitchTags: Record<PitchStatus, ReturnType<typeof Tag>> = {
  UNPUBLISHED: <Tag tone="neutral">Yayında değil</Tag>,
  HOURS_MISSING: <Tag tone="negative">Çalışma saati eksik</Tag>,
  PRICES_MISSING: <Tag tone="negative">Fiyat eksik</Tag>,
  PUBLISHED: <Tag tone="positive">Yayında</Tag>,
}
