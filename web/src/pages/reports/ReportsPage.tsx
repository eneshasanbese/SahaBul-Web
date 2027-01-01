import { ChartColumn } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../api/errors'
import { loadReport, type Report } from '../../api/reports'
import { useLiveLoad } from '../../api/useLiveLoad'
import { ErrorView } from '../../components/ErrorView'
import { FieldPair, SelectField } from '../../components/fields'
import { Skeleton } from '../../components/Skeleton'
import { StatusView } from '../../components/StatusView'
import { countOf, countText, money } from '../../format/formats'
import { turkeyToday } from '../../format/hourOptions'
import { useOnReturn } from '../../routing/useOnReturn'
import { OccupancyTable } from './OccupancyTable'
import { RangeDialog } from './RangeDialog'
import { daysOf, periodOptions, readDates } from './reportPeriod'
import './reports.css'

/** Ekran 21: Raporlar (FR-59, FR-60). Seçili saha ve tarih adreste durur; yenileyince kaybolmaz. */
export function ReportsPage() {
  const [params, setParams] = useSearchParams()
  const [choosingRange, setChoosingRange] = useState(false)
  const today = turkeyToday()
  const dates = readDates(params, today)
  const days = daysOf(dates, today)
  const pitchId = Number(params.get('pitch')) || null
  const { load, reload, refresh } = useLiveLoad(`report ${pitchId} ${days.from} ${days.to}`, () =>
    loadReport(days, pitchId),
  )
  useOnReturn(refresh)

  /** Son cevaptaki sahalar; başka seçim yüklenirken de alanlar yerinde kalır. */
  const lastPitches = useRef<Report['pitches'] | null>(null)
  if (load.status === 'ready') lastPitches.current = load.data.pitches
  const pitches = lastPitches.current

  const change = (values: Record<string, string | null>) => {
    const next = new URLSearchParams(params)
    for (const [name, value] of Object.entries(values)) {
      if (value === null) next.delete(name)
      else next.set(name, value)
    }
    setParams(next, { replace: true })
  }

  // Backend, adresteki sahayı kabul etmedi: saha yok veya başka işletmenin
  const unknownPitch = pitchId !== null && load.status === 'error' && load.error instanceof ApiError
  useEffect(() => {
    if (unknownPitch) change({ pitch: null })
  }, [unknownPitch])

  const changePeriod = (value: string) => {
    if (value === 'choose') setChoosingRange(true)
    else if (value !== 'range') change({ period: value === 'this-month' ? null : value, from: null, to: null })
  }

  return (
    <div className="reports-page">
      <header className="reports-header">
        <h1 className="page-title">Raporlar</h1>
        {pitches?.length !== 0 && (
          <div className="reports-fields">
            <FieldPair name="filter">
              {pitches?.length !== 1 && (
                <SelectField
                  name="pitch"
                  label="Saha"
                  value={pitches === null || pitchId === null ? 'all' : String(pitchId)}
                  onChange={(value) => change({ pitch: value === 'all' ? null : value })}
                  options={[
                    { value: 'all', label: 'Bütün sahalar' },
                    ...(pitches ?? []).map(({ id, name }) => ({ value: String(id), label: name })),
                  ]}
                  placeholder={null}
                  disabled={pitches === null}
                />
              )}
              <SelectField
                name="period"
                label="Tarih"
                value={dates.period}
                onChange={changePeriod}
                options={periodOptions(dates, today)}
                placeholder={null}
              />
            </FieldPair>
          </div>
        )}
      </header>
      {load.status === 'error' && !unknownPitch ? (
        <ErrorView error={load.error} onRetry={reload} />
      ) : load.status === 'ready' ? (
        <Content report={load.data} />
      ) : (
        <ReportSkeleton />
      )}
      {choosingRange && (
        <RangeDialog
          initial={days}
          onApply={({ from, to }) => {
            setChoosingRange(false)
            change({ period: null, from, to })
          }}
          onClose={() => setChoosingRange(false)}
        />
      )}
    </div>
  )
}

function Content({ report }: { report: Report }) {
  if (report.pitches.length === 0) {
    return (
      <StatusView
        testId="empty"
        icon={ChartColumn}
        title="Henüz sahan yok"
        text="Saha ekleyip rezervasyon alınca doluluk ve gelir burada görünür."
      />
    )
  }
  if (report.occupancyPercent === null) {
    return (
      <StatusView
        testId="empty"
        icon={ChartColumn}
        title="Bu aralıkta veri yok"
        text="Saha bu tarihlerde açık değildi. Başka bir tarih veya saha seç."
      />
    )
  }
  return (
    <div className="report" data-testid="report">
      <div className="report-part">
        <section className="card occupancy-card">
          <p>
            <strong data-testid="percent">%{report.occupancyPercent}</strong> doluluk
          </p>
          <div className="occupancy-bar" aria-hidden>
            <span style={{ width: `${report.occupancyPercent}%` }} />
          </div>
          <p className="report-note" data-testid="occupancy-note">
            {occupancyNote(report)}
          </p>
        </section>
        <h2 className="section-title">Gelir</h2>
        <dl className="card income-card">
          <IncomeRow
            name="app"
            label="Uygulama"
            note={`${countText(report.appBookings)} rezervasyon, iadeler düşülmüş`}
            amount={report.appIncome}
          />
          <IncomeRow
            name="phone"
            label="Telefon"
            note={`${countText(report.phoneBookings)} rezervasyon, tesiste ödenir`}
            amount={report.phoneIncome}
          />
          <IncomeRow name="total" label="Toplam" amount={report.totalIncome} />
        </dl>
        <p className="report-note">Gelir, ödemenin değil maçın tarihine yazılır.</p>
      </div>
      <div className="report-part">
        <h2 className="section-title occupancy-title">
          Gün ve saate göre doluluk <small>yüzde</small>
        </h2>
        <OccupancyTable rows={report.occupancy} />
      </div>
    </div>
  )
}

function IncomeRow({ name, label, note, amount }: { name: string; label: string; note?: string; amount: number }) {
  return (
    <div className={`income-${name}`} data-testid={`income-${name}`}>
      <dt>
        {label}
        {note !== undefined && <small>{note}</small>}
      </dt>
      <dd>{money(amount)}</dd>
    </div>
  )
}

/** "339 açık saatin 184'ü doldu. 4 kapatılmış saat sayılmadı." */
function occupancyNote({ openHours, bookedHours, closedHours }: Report): string {
  const booked = bookedHours === 0 ? 'hiçbiri dolmadı' : `${countOf(bookedHours)} doldu`
  const closed = closedHours > 0 ? ` ${countText(closedHours)} kapatılmış saat sayılmadı.` : ''
  return `${countText(openHours)} açık saatin ${booked}.${closed}`
}

function ReportSkeleton() {
  return (
    <div className="report" role="status" aria-label="Yükleniyor">
      <div className="report-part">
        <Skeleton height={112} />
        <Skeleton height={22} width={70} radius={6} />
        <Skeleton height={166} />
      </div>
      <div className="report-part">
        <Skeleton height={22} width={210} radius={6} />
        <Skeleton height={420} />
      </div>
    </div>
  )
}
