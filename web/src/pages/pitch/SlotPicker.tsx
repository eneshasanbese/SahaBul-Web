import { useLayoutEffect, useRef } from 'react'
import { shortErrorText } from '../../api/errors'
import type { DaySlots, Slot } from '../../api/pitches'
import type { Load } from '../../api/useLoad'
import { Spinner } from '../../components/Spinner'
import { hourText, weekdayText } from '../../format/formats'
import { daysFrom, turkeyHour } from '../../format/hourOptions'

interface Props {
  load: Load<DaySlots>
  onReload: () => void
  today: string
  day: string
  onDay: (day: string) => void
  selected: Slot | null
  onSlot: (slot: Slot) => void
  /** Saat ayrılırken gün ve saat değiştirilemez. */
  disabled: boolean
}

/** "Saat seç": gün kutuları ve seçili günün saatleri. Saatler gelmezse sayfanın kalanı durur. */
export function SlotPicker({ load, onReload, today, day, onDay, selected, onSlot, disabled }: Props) {
  const days = useRef<HTMLDivElement>(null)
  const content = useRef<HTMLDivElement>(null)
  const lastHeight = useRef(0)

  // Dar ekranda yana kayan günlerde seçili gün ortada açılır
  useLayoutEffect(() => {
    const list = days.current!
    const box = list.querySelector<HTMLElement>('[aria-pressed="true"]')
    if (box) list.scrollLeft = box.offsetLeft - (list.clientWidth - box.clientWidth) / 2
  }, [])

  // Gün değişirken sayfanın altı yerinden oynamasın
  useLayoutEffect(() => {
    if (load.status === 'ready') lastHeight.current = content.current!.offsetHeight
  })

  return (
    <div className="slot-picker">
      <h2 className="section-title">Saat seç</h2>
      <div ref={days} className="day-picker" role="group" aria-label="Gün">
        {daysFrom(today).map((date) => (
          <button
            key={date}
            type="button"
            className="day-box"
            aria-pressed={date === day}
            disabled={disabled}
            onClick={() => date !== day && onDay(date)}
            data-testid={`day-${date}`}
          >
            <span>{date === today ? 'Bugün' : weekdayText(date)}</span>
            <strong>{Number(date.slice(8))}</strong>
          </button>
        ))}
      </div>
      {load.status === 'ready' ? (
        <div ref={content}>
          <DayHours day={load.data} selected={selected} onSlot={onSlot} disabled={disabled} />
        </div>
      ) : (
        <div className="slots-placeholder" style={{ minHeight: lastHeight.current }}>
          {load.status === 'loading' ? (
            <Spinner size={22} />
          ) : (
            <p data-testid="slots-error">
              {shortErrorText(load.error)}
              <button type="button" className="link-button" onClick={onReload}>
                Yeniden dene
              </button>
            </p>
          )}
        </div>
      )}
    </div>
  )
}

type DayHoursProps = { day: DaySlots } & Pick<Props, 'selected' | 'onSlot' | 'disabled'>

function DayHours({ day, selected, onSlot, disabled }: DayHoursProps) {
  if (day.slots.length === 0) {
    return (
      <p className="info-box" data-testid="no-slots">
        {day.closed ? 'Saha bu gün kapalı.' : 'Bugün için saat kalmadı.'} Başka bir gün seç.
      </p>
    )
  }
  return (
    <>
      <div className="slot-grid" role="group" aria-label="Saat">
        {day.slots.map((slot) => {
          const hour = turkeyHour(slot.startsAt)
          return (
            <button
              key={slot.startsAt}
              type="button"
              className={slot.available ? 'slot-box' : 'slot-box slot-taken'}
              aria-pressed={slot.startsAt === selected?.startsAt}
              aria-label={slot.available ? undefined : `${hourText(hour)}, dolu`}
              disabled={disabled || !slot.available}
              onClick={() => onSlot(slot)}
              data-testid={`slot-${hour}`}
            >
              {hourText(hour)}
            </button>
          )
        })}
      </div>
      <p className="slot-legend" aria-hidden>
        <span className="legend-free">Boş</span>
        <span className="legend-taken">Dolu</span>
        {selected !== null && <span className="legend-selected">Seçili</span>}
      </p>
    </>
  )
}
