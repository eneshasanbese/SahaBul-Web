import { Lock, Phone } from 'lucide-react'
import type { FreeSlot } from '../../api/calendar'
import { Dialog } from '../../components/Dialog'
import { RowButton, RowCard } from '../../components/RowCard'
import { slotTime } from '../../format/formats'
import { slotPrice } from './SlotList'

interface Props {
  pitchName: string
  slot: FreeSlot
  published: boolean
  onPhoneBooking: () => void
  onCloseSlots: () => void
  onClose: () => void
}

/** Boş saate basınca açılan pencere: saatte ne yapılacağı seçilir. */
export function FreeSlotDialog({ pitchName, slot, published, onPhoneBooking, onCloseSlots, onClose }: Props) {
  const obstacle = published
    ? slot.price === null && 'Fiyatlar girilmeden telefon rezervasyonu girilemez.'
    : 'Yayında olmayan sahaya telefon rezervasyonu girilemez.'
  return (
    <Dialog title={slotTime(slot.startsAt)} onClose={onClose} testId="slot-dialog">
      <p className="dialog-note" data-testid="slot-note">
        {pitchName} · Boş · {slotPrice(slot.price)}
      </p>
      <div className="calendar-options">
        {obstacle && (
          <p className="info-box" data-testid="phone-booking-obstacle">
            {obstacle}
          </p>
        )}
        <RowCard>
          {!obstacle && (
            <RowButton icon={Phone} label="Telefon rezervasyonu gir" onClick={onPhoneBooking} testId="phone-booking" />
          )}
          <RowButton icon={Lock} label="Saati kapat" onClick={onCloseSlots} testId="close-slots" />
        </RowCard>
      </div>
    </Dialog>
  )
}
