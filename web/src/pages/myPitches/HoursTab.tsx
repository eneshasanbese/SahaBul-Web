import { Calendar, ChevronRight } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import type { BookingConflict } from '../../api/calendar'
import { hasCode, type ApiError } from '../../api/errors'
import {
  loadWorkingHours,
  updateWorkingHours,
  type ChangeResult,
  type DayHours,
  type WeekDay,
  type WorkingHours,
} from '../../api/myPitches'
import { useLiveLoad } from '../../api/useLiveLoad'
import { Button } from '../../components/Button'
import { ConflictDialog } from '../../components/ConflictDialog'
import { Dialog } from '../../components/Dialog'
import { ButtonField, FieldMessage } from '../../components/fields'
import { LeaveGuard } from '../../components/LeaveGuard'
import { MonthCalendar } from '../../components/MonthCalendar'
import { Skeleton } from '../../components/Skeleton'
import { useStrip } from '../../components/StripProvider'
import { Tag } from '../../components/Tag'
import { dateAt, dayDate } from '../../format/formats'
import { turkeyToday } from '../../format/hourOptions'
import { dayName, hoursText, isSameHours, overlapText, upcomingChanges } from '../../format/weekText'
import { useForm } from '../../forms/useForm'
import { useOnReturn } from '../../routing/useOnReturn'
import { DayHoursDialog } from './DayHoursDialog'
import { PitchErrorView } from '../../components/PitchErrorView'

const WEEK = [1, 2, 3, 4, 5, 6, 7]

interface Props {
  pitchId: number
  onSaved: () => void
  onSuspended: (error: ApiError) => void
}

/** Sahanın çalışma saatleri (FR-16). */
export function HoursTab({ pitchId, onSaved, onSuspended }: Props) {
  const hours = useLiveLoad(`pitch hours ${pitchId}`, () => loadWorkingHours(pitchId))
  const { load } = hours
  useOnReturn(hours.refresh)

  if (load.status === 'error') return <PitchErrorView error={load.error} onRetry={hours.reload} />
  if (load.status === 'loading') return <Skeleton height={480} />
  return (
    <HoursForm
      pitchId={pitchId}
      saved={load.data}
      onSaved={(saved) => {
        hours.setData(() => saved)
        onSaved()
      }}
      onSuspended={onSuspended}
    />
  )
}

/**
 * Yalnız başlangıç tarihi ve değiştirilen günler tutulur; diğer günler o tarihte geçerli saatlerden okunur. Tarih
 * değişince ve saatler yenilenince liste bu yüzden kendiliğinden güncellenir.
 */
function HoursForm({ pitchId, saved, onSaved, onSuspended }: Omit<Props, 'onSaved'> & {
  saved: WorkingHours
  onSaved: (saved: WorkingHours) => void
}) {
  /** Bugünse `null`. */
  const [validFrom, setValidFrom] = useState<string | null>(null)
  const [edits, setEdits] = useState<Record<number, DayHours>>({})
  const [dialog, setDialog] = useState<'validFrom' | number | null>(null)
  const [conflicts, setConflicts] = useState<BookingConflict[] | null>(null)
  const { formRef, errors, busy, send, clearErrors } = useForm()
  const { showInfo } = useStrip()
  const today = turkeyToday()

  const savedWeek = weekAt(saved, validFrom)
  const hoursOf = (day: number): DayHours | undefined => edits[day] ?? savedWeek?.[day - 1]
  const isChanged = (day: number) => !isSameHours(hoursOf(day), savedWeek?.[day - 1])
  const dirty = WEEK.some(isChanged)
  const week = WEEK.flatMap((day): WeekDay[] => {
    const hours = hoursOf(day)
    return hours ? [{ dayOfWeek: day, openHour: hours.openHour, closeHour: hours.closeHour }] : []
  })

  const submit = (event: FormEvent) => {
    event.preventDefault()
    void send({
      checks: {
        validFrom: validFrom !== null && validFrom < today ? 'Bugün veya sonraki bir gün seç.' : null,
        days: week.length < WEEK.length ? 'Bütün günlerin saatini gir veya günü kapalı işaretle.' : null,
      },
      request: async (): Promise<ChangeResult<WorkingHours>> => {
        // Aynı saatleri göndermek o tarihe gereksiz bir kayıt eklerdi
        if (!dirty) return { saved }
        try {
          return { saved: await updateWorkingHours(pitchId, validFrom === today ? null : validFrom, week) }
        } catch (error) {
          if (!hasCode(error, 'PITCH_HAS_BOOKINGS')) throw error
          return { conflicts: error.body.conflicts as BookingConflict[] }
        }
      },
      onSuccess: (result) => {
        if ('conflicts' in result) {
          setConflicts(result.conflicts)
          return
        }
        setEdits({})
        onSaved(result.saved)
        showInfo('Değişiklikler kaydedildi.')
      },
      fieldErrorsOf: (error) =>
        error.code === 'HOURS_OVERLAP' ? { days: overlapText(Number(error.body.dayOfWeek), week) } : undefined,
      onError: (error) => {
        if (!hasCode(error, 'OWNER_SUSPENDED')) return false
        onSuspended(error)
        return true
      },
    })
  }

  const apply = (day: number, hours: DayHours, everyDay: boolean) => {
    const days = everyDay ? WEEK : [day]
    setEdits((current) => ({ ...current, ...Object.fromEntries(days.map((changed) => [changed, hours])) }))
    clearErrors('days')
    setDialog(null)
  }

  return (
    <div className="pitch-edit-columns">
      <div className="pitch-edit-side">
        <p className="pitch-edit-note">
          Saatler tam saattir. Gece yarısından sonra kapanan günde kapanış, ertesi günün saatidir.
        </p>
        {upcomingChanges(saved).map((change) => (
          <div key={change.validFrom} className="info-box icon-info-box" data-testid={`change-${change.validFrom}`}>
            <Calendar size={18} aria-hidden />
            <p>
              <strong>{dateAt(change.validFrom, today)} değişecek:</strong> {change.text}.
            </p>
          </div>
        ))}
      </div>
      <form ref={formRef} className="card pitch-edit-form" onSubmit={submit} noValidate data-testid="hours-form">
        <ButtonField
          name="validFrom"
          label="Değişiklik ne zaman başlasın?"
          value={validFrom === null ? 'Bugün' : dayDate(validFrom)}
          helper="Geçmiş günler değişmez."
          error={errors.validFrom}
          disabled={busy}
          onClick={() => setDialog('validFrom')}
        />
        <div tabIndex={-1} className="week-hours" role="group" aria-label="Günler" aria-invalid={errors.days !== undefined}>
          <div className="card row-card">
            {WEEK.map((day) => (
              <DayRow
                key={day}
                day={day}
                hours={hoursOf(day)}
                changed={isChanged(day)}
                disabled={busy}
                onClick={() => setDialog(day)}
              />
            ))}
          </div>
          <FieldMessage name="days" error={errors.days} />
        </div>
        <Button type="submit" busy={busy} data-testid="submit">
          Kaydet
        </Button>
      </form>
      <LeaveGuard dirty={dirty} busy={busy} text="Çalışma saatlerinde yaptığın değişiklik silinir." />
      {dialog === 'validFrom' && (
        <Dialog title="Başlangıç tarihi" onClose={() => setDialog(null)} testId="date-dialog">
          <MonthCalendar
            today={today}
            min={today}
            value={validFrom ?? today}
            onChange={(day) => {
              setValidFrom(day === today ? null : day)
              // Listedeki saatler de değişir; günlerin hatası eskimiştir
              clearErrors('validFrom', 'days')
              setDialog(null)
            }}
          />
        </Dialog>
      )}
      {typeof dialog === 'number' && (
        <DayHoursDialog
          dayOfWeek={dialog}
          hours={hoursOf(dialog)}
          onApply={(hours, everyDay) => apply(dialog, hours, everyDay)}
          onClose={() => setDialog(null)}
        />
      )}
      {conflicts && (
        <ConflictDialog
          title="Çalışma saatleri değiştirilemedi"
          text={`Yeni saatlerin dışında kalan ${conflicts.length} kayıt var. Önce bunlar iptal edilmeli veya bitmeli:`}
          conflicts={conflicts}
          onClose={() => setConflicts(null)}
        />
      )}
    </div>
  )
}

interface DayRowProps {
  day: number
  hours: DayHours | undefined
  changed: boolean
  disabled: boolean
  onClick: () => void
}

function DayRow({ day, hours, changed, disabled, onClick }: DayRowProps) {
  const isOpen = hours !== undefined && hours.openHour !== null
  return (
    <button type="button" className="row" disabled={disabled} onClick={onClick} data-testid={`hours-${day}`}>
      <span>
        {dayName(day)} {changed && <Tag tone="positive">Değişti</Tag>}
      </span>
      <span className={isOpen ? 'row-value week-hours-open' : 'row-value'}>{hours ? hoursText(hours) : 'Seç'}</span>
      <ChevronRight size={16} aria-hidden />
    </button>
  )
}

/** Verilen günde geçerli hafta; `null` bugündür. */
function weekAt({ current, upcoming }: WorkingHours, date: string | null): WeekDay[] | null {
  if (date === null) return current
  return upcoming.findLast(({ validFrom }) => validFrom <= date)?.days ?? current
}
