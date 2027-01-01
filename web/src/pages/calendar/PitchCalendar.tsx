import { TriangleAlert } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import {
  addPhoneBooking,
  closeSlots,
  loadCalendarDay,
  reopenSlot,
  type BookingConflict,
  type CalendarData,
  type CalendarDay,
  type CalendarSlot,
  type ClosedSlot,
  type FreeSlot,
  type PhoneBooking,
} from '../../api/calendar'
import { hasCode } from '../../api/errors'
import { useLiveLoad } from '../../api/useLiveLoad'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { ConflictDialog } from '../../components/ConflictDialog'
import { DayPicker } from '../../components/DayPicker'
import { ErrorView } from '../../components/ErrorView'
import { Skeleton } from '../../components/Skeleton'
import { useStrip } from '../../components/StripProvider'
import { Tabs } from '../../components/Tabs'
import { dayDate, slotTime } from '../../format/formats'
import { daysFrom, turkeyToday } from '../../format/hourOptions'
import { useOnReturn } from '../../routing/useOnReturn'
import { CloseSlotsDialog } from './CloseSlotsDialog'
import { countsText } from './dayRules'
import { FreeSlotDialog } from './FreeSlotDialog'
import { PhoneBookingDialog } from './PhoneBookingDialog'
import { SlotList } from './SlotList'
import type { useCalendarPlace } from './useCalendarPlace'

/** Takvimde geriye gidilebilen gün sayısı (FR-30). */
export const DAYS_BACK = 30

const NOT_BOOKABLE = 'Bu saat artık seçilemez. Başka bir saat seç.'

/** Açık pencere. Saat ve gün, pencere açıldığı andaki hâlleridir; arkada yenilenen takvim pencereyi değiştirmez. */
type OpenDialog =
  | { kind: 'free' | 'phone' | 'close'; slot: FreeSlot; day: CalendarDay }
  | { kind: 'reopen'; slot: ClosedSlot }
  | { kind: 'conflicts'; conflicts: BookingConflict[] }

interface Props {
  data: CalendarData
  /** Yönetici takvimi yalnız görür (FR-69). */
  readOnly: boolean
  place: ReturnType<typeof useCalendarPlace>
  /** Sahibin askıya alındığı bir işlemde anlaşılınca çağrılır. */
  onSuspended: () => void
}

/** Sahaların sekmeleri, gün kutuları ve seçili sahanın seçili günü. */
export function PitchCalendar({ data, readOnly, place, onSuspended }: Props) {
  const { pitches, ownerSuspended } = data
  const pitch = pitches.find(({ id }) => String(id) === place.pitch) ?? pitches[0]!
  const day = useLiveLoad(`calendar day ${pitch.id} ${place.day}`, () => loadCalendarDay(pitch.id, place.day))
  const { load } = day
  const { showInfo } = useStrip()
  const [dialog, setDialog] = useState<OpenDialog | null>(null)
  const canEdit = !readOnly && !ownerSuspended
  useOnReturn(day.refresh)

  const today = useRef(turkeyToday())
  if (load.status === 'ready') today.current = load.data.today

  // Eski bir bağlantıdaki geçmiş gün yerine bugün açılır
  const outOfRange = load.status === 'error' && place.day !== null && hasCode(load.error, 'DATE_OUT_OF_RANGE')
  useEffect(() => {
    if (outOfRange) place.choose({ day: null })
  }, [outOfRange])

  /** Son istek hata aldı; işlem yine de yapılmış olabilir. */
  const failed = useRef(false)

  const closeDialog = () => {
    setDialog(null)
    if (failed.current) void day.afterChange()
    failed.current = false
  }

  /** İşlemi yapar; saatler yenilenince pencereyi kapatır. */
  const change = async (action: () => Promise<unknown>) => {
    try {
      await action()
    } catch (error) {
      failed.current = true
      if (!hasCode(error, 'OWNER_SUSPENDED')) throw error
      onSuspended()
      closeDialog()
      return
    }
    failed.current = false
    await day.afterChange()
    setDialog(null)
  }

  /** Saat kapatma ve açma: saat bu sırada başladıysa veya doluysa pencere kapanır. */
  const changeClosure = async (action: () => Promise<unknown>) => {
    try {
      await change(action)
    } catch (error) {
      if (hasCode(error, 'SLOT_NOT_BOOKABLE')) {
        closeDialog()
        showInfo(NOT_BOOKABLE)
      } else if (hasCode(error, 'PITCH_HAS_BOOKINGS')) {
        closeDialog()
        setDialog({ kind: 'conflicts', conflicts: error.body.conflicts as BookingConflict[] })
      } else {
        throw error
      }
    }
  }

  const reopen = async ({ closureId }: ClosedSlot) => {
    try {
      await reopenSlot(pitch.id, closureId)
    } catch (error) {
      // Saati bu sırada başkası açmış
      if (!hasCode(error, 'NOT_FOUND')) throw error
    }
  }

  /** `answerLost`: önceki denemenin cevabı gelmedi. O deneme kaydolduysa "saat dolu" hatası başarı sayılır. */
  const savePhoneBooking = async (booking: PhoneBooking, answerLost: boolean) => {
    try {
      await addPhoneBooking(pitch.id, booking)
    } catch (error) {
      if (!answerLost || !hasCode(error, 'SLOT_TAKEN')) throw error
      await day.afterChange()
      const saved = day
        .dataNow()
        ?.slots.some(
          (slot) =>
            slot.type === 'PHONE' &&
            slot.startsAt === booking.startsAt &&
            slot.customerName === booking.customerName,
        )
      if (!saved) throw error
    }
  }

  const actionOf = (slot: CalendarSlot) => {
    if (!canEdit || slot.started || load.status !== 'ready') return undefined
    if (slot.type === 'FREE') return () => setDialog({ kind: 'free', slot, day: load.data })
    if (slot.type === 'CLOSED') return () => setDialog({ kind: 'reopen', slot })
    return undefined
  }

  const openDialog = () => {
    switch (dialog?.kind) {
      case undefined:
        return null
      case 'free':
        return (
          <FreeSlotDialog
            pitchName={pitch.name}
            slot={dialog.slot}
            published={dialog.day.published}
            onPhoneBooking={() => setDialog({ ...dialog, kind: 'phone' })}
            onCloseSlots={() => setDialog({ ...dialog, kind: 'close' })}
            onClose={closeDialog}
          />
        )
      case 'phone':
        return (
          <PhoneBookingDialog
            pitchName={pitch.name}
            slot={dialog.slot}
            onSave={(booking, answerLost) => change(() => savePhoneBooking(booking, answerLost))}
            onClose={closeDialog}
          />
        )
      case 'close':
        return (
          <CloseSlotsDialog
            pitchName={pitch.name}
            day={dialog.day}
            slot={dialog.slot}
            onSave={(startsAt, hourCount) => changeClosure(() => closeSlots(pitch.id, startsAt, hourCount))}
            onClose={closeDialog}
          />
        )
      case 'reopen':
        return (
          <ConfirmDialog
            title="Saat açılsın mı?"
            text={`${pitch.name}, ${slotTime(dialog.slot.startsAt)}. Oyuncular bu saati yeniden ayırabilir.`}
            confirmLabel="Saati aç"
            confirmVariant="primary"
            cancelLabel="Vazgeç"
            onConfirm={() => changeClosure(() => reopen(dialog.slot))}
            onCancel={closeDialog}
          />
        )
      case 'conflicts':
        return (
          <ConflictDialog
            title="Saatler kapatılamadı"
            text={
              dialog.conflicts.length === 1
                ? 'Önce bu rezervasyonu iptal etmelisin:'
                : 'Önce bu rezervasyonları iptal etmelisin:'
            }
            conflicts={dialog.conflicts}
            onClose={closeDialog}
          />
        )
    }
  }

  return (
    <>
      <Tabs
        label="Sahalar"
        tabs={pitches.map(({ id, name }) => ({ value: String(id), label: name }))}
        value={String(pitch.id)}
        onChange={(value) => value !== String(pitch.id) && place.choose({ pitch: value })}
      />
      <div className="calendar-layout">
        <div className="calendar-side">
          {ownerSuspended && !readOnly && (
            <div className="info-box calendar-suspended" data-testid="owner-suspended">
              <TriangleAlert size={18} aria-hidden />
              <p>
                <strong>İşletme sahibinin hesabı askıda.</strong> Yalnız takvimi görebilir ve rezervasyon iptal
                edebilirsin.
              </p>
            </div>
          )}
          <DayPicker
            weeks
            days={daysFrom(today.current, DAYS_BACK)}
            today={today.current}
            value={place.day ?? today.current}
            onChange={(value) => place.choose({ day: value === today.current ? null : value })}
          />
        </div>
        {load.status === 'loading' || outOfRange ? (
          <DaySkeleton />
        ) : load.status === 'error' ? (
          <section className="calendar-day">
            <ErrorView error={load.error} onRetry={day.reload} />
          </section>
        ) : (
          <section className="calendar-day" data-testid="calendar-day">
            <header className="calendar-summary">
              <h2 data-testid="day-title">{dayDate(load.data.date)}</h2>
              <p data-testid="day-counts">{countsText(load.data)}</p>
            </header>
            {load.data.slots.length === 0 ? (
              <p className="info-box" data-testid="day-closed">
                {closedText(load.data, canEdit)}
              </p>
            ) : (
              <SlotList day={load.data} actionOf={actionOf} />
            )}
          </section>
        )}
      </div>
      {openDialog()}
    </>
  )
}

/** Sahayı değiştiremeyen kişiye ne yapacağını anlatan cümle yazılmaz. */
function closedText({ hoursEntered }: CalendarDay, canEdit: boolean): string {
  const text = hoursEntered ? 'Saha bu gün kapalı.' : 'Bu sahanın çalışma saatleri girilmemiş.'
  if (!canEdit) return text
  return `${text} ${hoursEntered ? "Çalışma saatlerini Sahalar'dan değiştirebilirsin." : "Sahalar'dan ekleyebilirsin."}`
}

export function DaySkeleton() {
  return (
    <section className="calendar-day" role="status" aria-label="Yükleniyor" data-testid="day-loading">
      <Skeleton height={16} width={150} radius={5} />
      <div className="calendar-skeleton">
        {Array.from({ length: 8 }, (_, index) => (
          <div key={index} className="calendar-row">
            <span className="calendar-hour">
              <Skeleton height={14} width={34} radius={5} />
            </span>
            <div className="calendar-skeleton-slot">
              <Skeleton height={52} radius={12} />
            </div>
          </div>
        ))}
      </div>
    </section>
  )
}
