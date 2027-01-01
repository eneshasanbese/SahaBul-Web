import type { ReactNode } from 'react'
import { Link, type LinkProps } from 'react-router'
import { hourRange, money, monthText, weekdayText } from '../format/formats'
import { turkeyDay, turkeyHour } from '../format/hourOptions'
import './booking-card.css'

interface Props {
  businessName: string
  pitchName: string
  districtName: string
  startsAt: string
  /** Verilmezse tutar yazmaz. */
  price?: number
  /** Verilirse kartın her yeri bu sayfayı açar. */
  link?: Pick<LinkProps, 'to' | 'state'>
  /** Ayrıntısı şu an yanında açık olan kart. */
  current?: boolean
  /** Saatin yanındaki etiket. */
  tag?: ReactNode
  /** Saatin satırında en sağdaki bilgi. */
  extra?: ReactNode
  /** Çizginin altında, kartın genişliğince duran kısım. */
  children?: ReactNode
  testId?: string
}

/** Bir rezervasyonun tarihi, yeri, saati ve tutarı. */
export function BookingCard(props: Props) {
  const { businessName, pitchName, districtName, startsAt, price, link, current = false, tag, extra } = props
  const day = turkeyDay(startsAt)
  return (
    <article
      className={current ? 'card booking-card booking-card-current' : 'card booking-card'}
      data-testid={props.testId ?? 'booking-card'}
    >
      <p className="booking-card-date">
        <span>{monthText(day)}</span>
        <strong>{Number(day.slice(8))}</strong>
        <span>{weekdayText(day)}</span>
      </p>
      <div className="booking-card-text">
        <p className="booking-card-title">
          <strong>
            {link ? (
              <Link {...link} className="booking-card-link" aria-current={current || undefined}>
                {businessName}
              </Link>
            ) : (
              businessName
            )}
          </strong>
          {price !== undefined && <span>{money(price)}</span>}
        </p>
        <p className="booking-card-pitch">
          {pitchName} · {districtName}
        </p>
        <div className="booking-card-hour">
          <span>{hourRange(turkeyHour(startsAt))}</span>
          {tag}
          {extra !== undefined && <span className="booking-card-extra">{extra}</span>}
        </div>
      </div>
      {props.children && <div className="booking-card-foot">{props.children}</div>}
    </article>
  )
}
