import { paths } from '../../routing/pages'

export type BookingTab = 'upcoming' | 'past' | 'cancelled'

export const tabs: { value: BookingTab; label: string }[] = [
  { value: 'upcoming', label: 'Gelecek' },
  { value: 'past', label: 'Geçmiş' },
  { value: 'cancelled', label: 'İptal edilmiş' },
]

/** Adresteki sekme; yazmıyorsa veya tanınmıyorsa Gelecek. */
export function readTab(params: URLSearchParams): BookingTab {
  return tabs.find(({ value }) => value === params.get('tab'))?.value ?? 'upcoming'
}

/** Listenin adresi; `id` verilirse o rezervasyonun ayrıntısınınki. */
export function bookingsPath(tab: BookingTab, id?: number): string {
  const path = id === undefined ? paths.bookings : `${paths.bookings}/${id}`
  return tab === 'upcoming' ? path : `${path}?tab=${tab}`
}
