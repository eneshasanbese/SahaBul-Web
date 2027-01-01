import { LandPlot, Lock } from 'lucide-react'
import { hasCode, isNotFound, type AppError } from '../../api/errors'
import { ErrorView } from '../../components/ErrorView'
import { StatusView } from '../../components/StatusView'

/** Sahaların yerinde duran hata. Sahip askıdaysa çalışan sahaları göremez ve değiştiremez (FR-70). */
export function PitchErrorView({ error, onRetry }: { error: AppError; onRetry: () => void }) {
  if (hasCode(error, 'OWNER_SUSPENDED')) {
    return (
      <StatusView
        testId="owner-suspended"
        icon={Lock}
        title="İşletme sahibinin hesabı askıda"
        text="Saha bilgileri şu an görüntülenemez ve değiştirilemez."
      />
    )
  }
  // Adres elle yazılmış olabilir; başka işletmenin sahası da yok gibi görünür
  if (isNotFound(error) || hasCode(error, 'ACCESS_DENIED')) {
    return (
      <StatusView
        testId="pitch-missing"
        icon={LandPlot}
        title="Saha bulunamadı"
        text="Düzenlemek istediğin sahayı Sahalar'dan açabilirsin."
      />
    )
  }
  return <ErrorView error={error} onRetry={onRetry} />
}
