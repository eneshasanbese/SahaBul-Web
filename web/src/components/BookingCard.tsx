import { hourRange, money, monthText, weekdayText } from '../format/formats'
import { turkeyDay, turkeyHour } from '../format/hourOptions'
import './booking-card.css'

interface Props {
  businessName: string
  pitchName: string
  districtName: string
  startsAt: string
  price: number
}

/** Bir rezervasyonun tarihi, yeri, saati ve tutarı. */
export function BookingCard({ businessName, pitchName, districtName, startsAt, price }: Props) {
  const day = turkeyDay(startsAt)
  return (
    <article className="card booking-card" data-testid="booking-card">
      <p className="booking-card-date">
        <span>{monthText(day)}</span>
        <strong>{Number(day.slice(8))}</strong>
        <span>{weekdayText(day)}</span>
      </p>
      <div className="booking-card-text">
        <p className="booking-card-title">
          <strong>{businessName}</strong>
          <span>{money(price)}</span>
        </p>
        <p className="booking-card-pitch">
          {pitchName} · {districtName}
        </p>
        <p className="booking-card-hour">{hourRange(turkeyHour(startsAt))}</p>
      </div>
    </article>
  )
}
