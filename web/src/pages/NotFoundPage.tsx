import { SearchX } from 'lucide-react'
import { useEffect } from 'react'
import { ButtonLink } from '../components/Button'
import { StatusView } from '../components/StatusView'

export function NotFoundPage() {
  useEffect(() => {
    document.title = 'Sayfa bulunamadı · SahaBul'
  }, [])

  return (
    <StatusView
      testId="not-found"
      icon={SearchX}
      title="Sayfa bulunamadı"
      text="Adres yanlış yazılmış veya sayfa kaldırılmış olabilir."
    >
      <ButtonLink to="/">Ana sayfaya dön</ButtonLink>
    </StatusView>
  )
}
