import { TriangleAlert, WifiOff } from 'lucide-react'
import { ConnectionError, type AppError } from '../api/errors'
import { Button } from './Button'
import { StatusView } from './StatusView'

/** Sayfa açılırken çıkan bağlantı veya sunucu hatası. */
export function ErrorView({ error, onRetry }: { error: AppError; onRetry: () => void }) {
  const offline = error instanceof ConnectionError
  return (
    <StatusView
      testId="error-view"
      icon={offline ? WifiOff : TriangleAlert}
      title={offline ? 'Bağlantı kurulamadı' : 'Bir sorun oluştu'}
      text={
        offline ? 'İnternetini kontrol edip yeniden dene.' : 'Sorun bizden kaynaklanıyor. Biraz sonra yeniden dene.'
      }
    >
      <Button onClick={onRetry} data-testid="retry">
        Yeniden dene
      </Button>
    </StatusView>
  )
}
