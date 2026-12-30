import { useLayoutEffect, useRef } from 'react'
import { dayDate, weekdayText } from '../format/formats'
import './day-picker.css'

interface Props {
  days: string[]
  today: string
  value: string
  onChange: (day: string) => void
  disabled?: boolean
  /** Geniş ekranda her satır pazartesiden başlayan bir haftadır; verilmezse kutular sırayla dizilir. */
  weeks?: boolean
}

/** Gün kutuları. Dar ekranda tek sıradır ve yana kayar. */
export function DayPicker({ days, today, value, onChange, disabled, weeks = false }: Props) {
  const list = useRef<HTMLDivElement>(null)

  // Dar ekranda yana kayan günlerde seçili gün ortada açılır
  useLayoutEffect(() => {
    const element = list.current!
    const box = element.querySelector<HTMLElement>('[aria-pressed="true"]')
    if (box) element.scrollLeft = box.offsetLeft - (element.clientWidth - box.clientWidth) / 2
  }, [])

  return (
    <div ref={list} className={weeks ? 'day-picker day-picker-weeks' : 'day-picker'} role="group" aria-label="Gün">
      {days.map((day, index) => (
        <button
          key={day}
          type="button"
          className={day < today ? 'day-box day-box-past' : 'day-box'}
          style={weeks && index === 0 ? { gridColumnStart: weekdayNumber(day) } : undefined}
          aria-pressed={day === value}
          aria-label={dayDate(day)}
          disabled={disabled}
          onClick={() => day !== value && onChange(day)}
          data-testid={`day-${day}`}
        >
          <span>{day === today ? 'Bugün' : weekdayText(day)}</span>
          <strong>{Number(day.slice(8))}</strong>
        </button>
      ))}
    </div>
  )
}

/** Pazartesi 1, pazar 7. */
function weekdayNumber(day: string): number {
  return new Date(`${day}T00:00:00Z`).getUTCDay() || 7
}
