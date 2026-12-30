import { Hammer } from 'lucide-react'
import { StatusView } from '../components/StatusView'

/** Henüz yazılmamış sayfanın yerinde durur. */
export function ComingSoonPage({ title }: { title: string }) {
  return <StatusView testId="coming-soon" icon={Hammer} title={title} text="Bu sayfa hazırlanıyor." />
}
