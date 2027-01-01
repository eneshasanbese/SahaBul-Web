import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useState } from 'react'
import { dayDate, monthTitle } from '../format/formats'
import { addMonths, daysOfMonth, monthOf, weekdayNumber } from '../format/months'
import './month-calendar.css'

interface Props {
  today: string
  value: string
  /** Bundan önceki günler seçilemez. */
  min: string
  onChange: (day: string) => void
}

/** Ay ay gezilen takvimden bir gün seçilir. */
export function MonthCalendar({ today, value, min, onChange }: Props) {
  const [month, setMonth] = useState(monthOf(value))
  const days = daysOfMonth(month)
  return (
    <div className="month-calendar">
      <header>
        <button
          type="button"
          onClick={() => setMonth(addMonths(month, -1))}
          disabled={month <= monthOf(min)}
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
            className={day === today ? 'month-calendar-today' : undefined}
            style={index === 0 ? { gridColumnStart: weekdayNumber(day) } : undefined}
            disabled={day < min}
            aria-pressed={day === value}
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
