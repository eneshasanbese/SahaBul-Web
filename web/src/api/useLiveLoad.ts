import { useEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { ApiError, type AppError } from './errors'
import type { Load } from './useLoad'

/** Geri dönülünce hemen gösterilecek verilerden kaçı saklanır. */
const REMEMBERED = 20

interface State<T> {
  key: string
  load: Load<T>
}

/** Bırakılan sayfaların verileri, tarayıcı geçmişindeki yerlerine göre. */
const remembered = new Map<string, State<unknown>>()

/**
 * Sayfa dururken yenilenebilen veri. `key` değişince baştan yüklenir. Tarayıcının geri düğmesiyle dönünce eski veri
 * hemen görünür ve arkada yenilenir; bağlantı kurulamazsa eski veri kalır.
 */
export function useLiveLoad<T>(key: string, request: () => Promise<T>) {
  const visit = useLocation().key
  const [state, setState] = useState<State<T>>(
    () => (remembered.get(`${visit} ${key}`) as State<T> | undefined) ?? { key, load: { status: 'loading' } },
  )
  const latest = useRef(state)
  const lastRequest = useRef(0)

  const update = (load: Load<T>) => {
    latest.current = { key, load }
    setState(latest.current)
  }

  /** Beklenen cevap yok sayılır. */
  const cancel = () => {
    lastRequest.current++
  }

  /** `background`: ekrandaki veri dururken. `keepOnError`: bağlantı kurulamazsa eski veri kalır. */
  const run = async (background: boolean, keepOnError = background) => {
    const number = ++lastRequest.current
    if (!background) update({ status: 'loading' })
    try {
      const data = await request()
      if (number === lastRequest.current) update({ status: 'ready', data })
    } catch (error) {
      if (number !== lastRequest.current) return
      // Backend isteği reddettiyse (ör. saha yayından kalktı) eski veri artık geçerli değildir
      const rejected = error instanceof ApiError && error.status !== 401
      if (!keepOnError || rejected) update({ status: 'error', error: error as AppError })
    }
  }

  const isReady = () => latest.current.key === key && latest.current.load.status === 'ready'

  /** `afterChange`'in süren isteği, hangi anahtar için olduğuyla. */
  const changingKey = useRef<string | null>(null)

  /** Ekrandaki veri dururken yeniler; henüz veri yoksa baştan yükler. */
  const refresh = () => {
    // Araya giren istek, işlemin sonucunu bekleyen pencereyi eski veriyle kapatırdı
    if (changingKey.current !== key) void run(isReady())
  }

  /**
   * Veriyi değiştiren bir işlemden sonra yeniler; dönüşü beklenince veri günceldir. Yenilenemezse eski veri
   * kalmaz, yerine hata gelir; yoksa kişi yaptığı işlemi olmamış sanırdı.
   */
  const afterChange = async () => {
    changingKey.current = key
    await run(isReady(), false)
    if (changingKey.current === key) changingKey.current = null
  }

  const setData = (change: (data: T) => T) => {
    const { load } = latest.current
    if (load.status !== 'ready') return
    cancel()
    update({ status: 'ready', data: change(load.data) })
  }

  const setError = (error: AppError) => {
    cancel()
    update({ status: 'error', error })
  }

  /** Son veri; istek sürerken değişmiş olabileceği için çizimdeki değerden yenidir. */
  const dataNow = () => (latest.current.load.status === 'ready' ? latest.current.load.data : null)

  useEffect(() => {
    refresh()
    return cancel
    // Yalnız anahtar değişince yeniden yüklenir
  }, [key])

  const visitNow = useRef(visit)
  visitNow.current = visit
  useEffect(
    () => () => {
      if (latest.current.load.status !== 'ready') return
      const place = `${visitNow.current} ${latest.current.key}`
      remembered.delete(place)
      remembered.set(place, latest.current)
      if (remembered.size > REMEMBERED) remembered.delete(remembered.keys().next().value!)
    },
    [],
  )

  const load: Load<T> = state.key === key ? state.load : { status: 'loading' }
  return { load, reload: () => void run(false), refresh, afterChange, cancel, setData, setError, dataNow }
}
