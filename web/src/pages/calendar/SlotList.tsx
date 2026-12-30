import { Lock, Phone, Plus, Smartphone, Timer } from 'lucide-react'
import { Fragment, useLayoutEffect, useRef, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import type { CalendarDay, CalendarSlot } from '../../api/calendar'
import { hourText, money, timeAt } from '../../format/formats'
import { turkeyHour } from '../../format/hourOptions'
import { paths } from '../../routing/pages'
import { gapBefore } from './dayRules'

/** Listelerin bırakıldığı kaydırma yeri, tarayıcı geçmişindeki yerlerine göre. */
const places = new Map<string, number>()

interface Props {
  day: CalendarDay
  /** Boş veya kapalı saate basınca yapılacak iş; basılamayan saatte `undefined` döner. */
  actionOf: (slot: CalendarSlot) => (() => void) | undefined
}

/**
 * Günün saatleri kendi içinde kayar; üstündeki seçimler yerinde kalır. Bugün, içinde bulunulan saat üstte duracak
 * kadar kaymış açılır; rezervasyondan geri dönünce liste bırakıldığı yerdedir.
 */
export function SlotList({ day, actionOf }: Props) {
  const list = useRef<HTMLDivElement>(null)
  const visit = useLocation().key
  const visitNow = useRef(visit)
  visitNow.current = visit

  const currentIndex = day.date === day.today ? day.slots.findLastIndex((slot) => slot.started) : -1

  // Yalnız açılışta: arkada yenilenen liste yerinden oynamaz
  useLayoutEffect(() => {
    const element = list.current!
    const current = element.querySelector<HTMLElement>('[data-current]')
    element.scrollTop = places.get(visit) ?? current?.offsetTop ?? 0
    return () => {
      places.set(visitNow.current, element.scrollTop)
    }
  }, [])

  return (
    <div ref={list} className="calendar-slots" data-testid="slots">
      {day.slots.map((slot, index) => {
        const gap = gapBefore(day, index)
        return (
          <Fragment key={slot.startsAt}>
            {gap !== null && (
              <p className="calendar-gap" data-testid="gap">
                {gap}
              </p>
            )}
            <SlotRow slot={slot} current={index === currentIndex} onClick={actionOf(slot)} />
          </Fragment>
        )
      })}
    </div>
  )
}

interface RowProps {
  slot: CalendarSlot
  current: boolean
  onClick?: () => void
}

function SlotRow({ slot, current, onClick }: RowProps) {
  const hour = turkeyHour(slot.startsAt)
  const box = {
    className: `calendar-slot calendar-slot-${slot.type.toLowerCase()}`,
    'data-testid': `slot-${hour}`,
    children: <SlotContent slot={slot} canAdd={onClick !== undefined} />,
  }
  const rowClass = slot.started ? 'calendar-row calendar-row-started' : 'calendar-row'
  return (
    <div className={rowClass} data-current={current || undefined}>
      <span className="calendar-hour">{hourText(hour)}</span>
      {slot.type === 'APP' || slot.type === 'PHONE' ? (
        <Link to={`${paths.bookings}/${slot.bookingId}`} {...box} />
      ) : onClick ? (
        <button type="button" onClick={onClick} {...box} />
      ) : (
        <div {...box} />
      )}
    </div>
  )
}

function SlotContent({ slot, canAdd }: { slot: CalendarSlot; canAdd: boolean }) {
  switch (slot.type) {
    case 'APP':
      return texts(slot.customerName, money(slot.price), <Source icon={Smartphone} label="Uygulama" />)
    case 'PHONE':
      return texts(slot.customerName, money(slot.price), <Source icon={Phone} label="Telefon" />)
    case 'HELD':
      return texts('Ödeme bekliyor', `En geç ${timeAt(slot.holdExpiresAt)} boşalır`, <Timer size={16} aria-hidden />)
    case 'CLOSED':
      return texts('Kapalı', `${slot.closedByName} kapattı`, <Lock size={16} aria-hidden />)
    case 'FREE':
      return texts(
        'Boş',
        slot.started ? null : slotPrice(slot.price),
        canAdd && <Plus size={20} className="calendar-plus" aria-hidden />,
      )
  }
}

/** "1.500 TL"; sahanın fiyatı eksikse "Fiyat eksik". */
export function slotPrice(price: number | null): string {
  return price === null ? 'Fiyat eksik' : money(price)
}

function texts(title: string, description: string | null, mark: ReactNode) {
  return (
    <>
      <span className="calendar-slot-texts">
        <strong>{title}</strong>
        {description !== null && <span>{description}</span>}
      </span>
      {mark}
    </>
  )
}

function Source({ icon: Icon, label }: { icon: typeof Phone; label: string }) {
  return (
    <span className="calendar-source">
      <Icon size={16} aria-hidden />
      {label}
    </span>
  )
}
