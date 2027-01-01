import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useState } from 'react'
import { dayDate, monthTitle } from '../format/formats'
import { addMonths, daysOfMonth, monthOf, weekdayNumber } from '../format/months'
import './month-calendar.css'

interface Props {
  today: string
  value: string
  /** Aralık seçiliyorsa son günü; `value` ilk günüdür. Takvim son günün ayıyla açılır. */
  end?: string
  /** Bundan önceki günler seçilemez. */
  min?: string
  /** Bundan sonraki günler seçilemez. */
  max?: string
  onChange: (day: string) => void
}

/** Ay ay gezilen takvim; basılan gün `onChange`'e verilir. */
export function MonthCalendar({ today, value, end = value, min, max, onChange }: Props) {
  const [month, setMonth] = useState(monthOf(end))
  const days = daysOfMonth(month)
  const classOf = (day: string) => {
    const names = []
    if (day === today) names.push('month-calendar-today')
    if (day > value && day < end) names.push('month-calendar-between')
    return names.join(' ') || undefined
  }
  return (
    <div className="month-calendar">
      <header>
        <button
          type="button"
          onClick={() => setMonth(addMonths(month, -1))}
          disabled={min !== undefined && month <= monthOf(min)}
          aria-label="Önceki ay"
          data-testid="previous-month"
        >
          <ChevronLeft size={22} aria-hidden />
        </button>
        <h3 aria-live="polite" data-testid="month">
          {monthTitle(month)}
        </h3>
        <button
          type="button"
          onClick={() => setMonth(addMonths(month, 1))}
          disabled={max !== undefined && month >= monthOf(max)}
          aria-label="Sonraki ay"
          data-testid="next-month"
        >
          <ChevronRight size={22} aria-hidden />
        </button>
      </header>
      <div className="month-calendar-days">
        {['Pzt', 'Sal', 'Çar', 'Per', 'Cum', 'Cmt', 'Paz'].map((name) => (
          <span key={name} aria-hidden>
            {name}
          </span>
        ))}
        {days.map((day, index) => (
          <button
            key={day}
            type="button"
            className={classOf(day)}
            style={index === 0 ? { gridColumnStart: weekdayNumber(day) } : undefined}
            disabled={(min !== undefined && day < min) || (max !== undefined && day > max)}
            aria-pressed={day === value || day === end}
            aria-label={dayDate(day)}
            onClick={() => onChange(day)}
            data-testid={`day-${day}`}
          >
            {index + 1}
          </button>
        ))}
      </div>
    </div>
  )
}
