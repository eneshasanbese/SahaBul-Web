import { Eye, EyeOff } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import type { BookingConflict } from '../../api/calendar'
import { hasCode, type AppError } from '../../api/errors'
import { publishPitch, unpublishPitch, type MyPitch } from '../../api/myPitches'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { ConflictDialog } from '../../components/ConflictDialog'
import { PitchStatusTag } from '../../components/PitchStatusTag'
import { ActionRow, DangerRow } from '../../components/RowCard'
import { useStrip } from '../../components/StripProvider'

interface Props {
  pitch: MyPitch
  onSaved: (pitch: MyPitch) => void
}

/** Sahanın yayın durumu. Yalnız sahip görür; yayına alır ve yayından kaldırır (FR-15). */
export function PublishCard({ pitch, onSaved }: Props) {
  const [publishing, setPublishing] = useState(false)
  const [asking, setAsking] = useState(false)
  const [conflicts, setConflicts] = useState<BookingConflict[] | null>(null)
  const { showError } = useStrip()
  const open = useRef(false)
  useEffect(() => {
    open.current = true
    return () => {
      open.current = false
    }
  }, [])

  const publish = async () => {
    setPublishing(true)
    try {
      onSaved(await publishPitch(pitch.id))
    } catch (error) {
      if (open.current) showError(error as AppError, () => void publish())
    } finally {
      setPublishing(false)
    }
  }

  const unpublish = async () => {
    try {
      onSaved(await unpublishPitch(pitch.id))
    } catch (error) {
      if (!hasCode(error, 'PITCH_HAS_BOOKINGS')) throw error
      setConflicts(error.body.conflicts as BookingConflict[])
    }
    setAsking(false)
  }

  return (
    <section className="card row-card" data-testid="publish-card">
      <div className="pitch-publish-text">
        <PitchStatusTag status={pitch.status} />
        <p>{statusText(pitch)}</p>
      </div>
      {pitch.status === 'UNPUBLISHED' ? (
        <ActionRow icon={Eye} label="Yayına al" testId="publish" busy={publishing} onClick={() => void publish()} />
      ) : (
        <DangerRow icon={EyeOff} label="Yayından kaldır" testId="unpublish" onClick={() => setAsking(true)} />
      )}
      {asking && (
        <ConfirmDialog
          title="Saha yayından kaldırılsın mı?"
          text="Oyuncular sahayı göremez ve saat ayıramaz, telefon rezervasyonu da girilemez. Takvim, yorumlar ve bilgiler silinmez."
          confirmLabel="Yayından kaldır"
          cancelLabel="Vazgeç"
          onConfirm={unpublish}
          onCancel={() => setAsking(false)}
        />
      )}
      {conflicts && (
        <ConflictDialog
          title="Saha yayından kaldırılamadı"
          text={`Bu sahada ${conflicts.length} kayıt var. Önce bunlar iptal edilmeli veya bitmeli:`}
          conflicts={conflicts}
          onClose={() => setConflicts(null)}
        />
      )}
    </section>
  )
}

function statusText({ status, hoursMissing, pricesMissing }: MyPitch): string {
  switch (status) {
    case 'PUBLISHED':
      return 'Oyuncular sahayı görür ve saat ayırabilir.'
    case 'HOURS_MISSING':
      return pricesMissing
        ? 'Çalışma saatleri ve fiyatlar girilmeden oyuncular sahayı görmez.'
        : 'Çalışma saatleri girilmeden oyuncular saat ayıramaz.'
    case 'PRICES_MISSING':
      return 'Fiyatlar girilmeden oyuncular sahayı görmez.'
    case 'UNPUBLISHED': {
      const missing = [pricesMissing && 'fiyatlar', hoursMissing && 'çalışma saatleri'].filter(Boolean)
      const details = missing.length === 0 ? 'Fiyatlar ve çalışma saatleri tamam.' : `Eksik: ${missing.join(', ')}.`
      return `Oyuncular sahayı görmez. ${details}`
    }
  }
}
