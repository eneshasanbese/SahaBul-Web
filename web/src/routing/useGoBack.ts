import { useNavigate } from 'react-router'

/** Önceki sayfaya döner; sayfa adresi yazılarak açıldıysa dönülecek yer olmadığı için `fallback` açılır. */
export function useGoBack(fallback: string): () => void {
  const navigate = useNavigate()
  return () => {
    // Sıra numarasını React Router tutar; sitenin ilk sayfasında 0'dır
    const { idx = 0 } = (window.history.state ?? {}) as { idx?: number }
    void (idx === 0 ? navigate(fallback) : navigate(-1))
  }
}
