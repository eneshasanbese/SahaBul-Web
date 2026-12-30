import { LandPlot, Store } from 'lucide-react'
import { useLocation, useNavigate, useParams } from 'react-router'
import { loadCalendar } from '../../api/calendar'
import { isNotFound } from '../../api/errors'
import { useLiveLoad } from '../../api/useLiveLoad'
import { DayPicker } from '../../components/DayPicker'
import { ErrorView } from '../../components/ErrorView'
import { PageHeader } from '../../components/PageHeader'
import { StatusView } from '../../components/StatusView'
import { daysFrom, turkeyToday } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { useOnReturn } from '../../routing/useOnReturn'
import { visitorOf, type Visitor } from '../../routing/visitor'
import { useSession } from '../../session/SessionProvider'
import { DAYS_BACK, DaySkeleton, PitchCalendar } from './PitchCalendar'
import { useCalendarPlace } from './useCalendarPlace'
import './calendar.css'

/** Ekran 17: Takvim. Yönetici bir işletmenin takvimini adresindeki kimlikle açar; diğerleri kendi işletmesini görür. */
export function CalendarPage() {
  const { businessId } = useParams()
  const id = businessId === undefined ? null : /^[1-9]\d{0,17}$/.test(businessId) ? Number(businessId) : 0
  return <BusinessCalendar key={id} businessId={id} />
}

function BusinessCalendar({ businessId }: { businessId: number | null }) {
  const { user } = useSession()
  const calendar = useLiveLoad(`calendar ${businessId}`, () => loadCalendar(businessId))
  const place = useCalendarPlace()
  const { load } = calendar
  useOnReturn(calendar.refresh)

  const content = () => {
    if (load.status === 'error') {
      if (isNotFound(load.error)) return <MissingBusiness />
      return <ErrorView error={load.error} onRetry={calendar.reload} />
    }
    if (load.status === 'loading') {
      const today = turkeyToday()
      return (
        <div className="calendar-layout">
          <div className="calendar-side">
            <DayPicker
              weeks
              days={daysFrom(today, DAYS_BACK)}
              today={today}
              value={place.day ?? today}
              onChange={(day) => place.choose({ day: day === today ? null : day })}
            />
          </div>
          <DaySkeleton />
        </div>
      )
    }
    if (load.data.pitches.length === 0) {
      return <StatusView testId="empty" icon={LandPlot} {...emptyText(visitorOf(user))} />
    }
    return (
      <PitchCalendar data={load.data} readOnly={businessId !== null} place={place} onSuspended={calendar.refresh} />
    )
  }

  return (
    <div className="calendar-page">
      {businessId === null ? (
        <h1 className="page-title">Takvim</h1>
      ) : (
        <BusinessHeader name={load.status === 'ready' ? load.data.businessName : 'Takvim'} />
      )}
      {content()}
    </div>
  )
}

/** Yöneticide başlık işletmenin adıdır; geri düğmesi İşletmeler'e döner. */
function BusinessHeader({ name }: { name: string }) {
  const navigate = useNavigate()
  const opened = useLocation().key === 'default'
  return <PageHeader title={name} onBack={() => void (opened ? navigate(paths.businesses) : navigate(-1))} />
}

function MissingBusiness() {
  return (
    <StatusView
      testId="business-missing"
      icon={Store}
      title="İşletme bulunamadı"
      text="Takvimini görmek istediğin işletmeyi İşletmeler'den açabilirsin."
    />
  )
}

function emptyText(visitor: Visitor): { title: string; text: string } {
  if (visitor === 'owner') {
    return { title: 'Henüz sahan yok', text: "Sahalar'dan ilk sahanı ekleyince saatleri burada görünür." }
  }
  return {
    title: 'Henüz saha yok',
    text:
      visitor === 'admin'
        ? 'İşletme sahibi henüz saha eklemedi.'
        : 'İşletme sahibi saha ekleyince saatleri burada görünür.',
  }
}
