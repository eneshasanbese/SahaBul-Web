import { useSearchParams } from 'react-router'
import { isDay } from '../../format/hourOptions'

/** Takvimin adreste duran saha ve gün seçimi. */
export function useCalendarPlace() {
  const [params, setParams] = useSearchParams()
  const pitch = params.get('pitch')
  const date = params.get('date')
  /** Bugün için `null`; gece yarısı geçince gün kendiliğinden kayar. */
  const day = date !== null && isDay(date) ? date : null

  /** Verilmeyen seçim korunur. */
  const choose = (change: { pitch?: string; day?: string | null }) => {
    const next = { pitch, day, ...change }
    const query = new URLSearchParams()
    if (next.pitch !== null) query.set('pitch', next.pitch)
    if (next.day !== null) query.set('date', next.day)
    setParams(query, { replace: true })
  }

  return { pitch, day, choose }
}
