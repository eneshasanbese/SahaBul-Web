import './skeleton.css'

interface Props {
  height: number
  /** Verilmezse bulunduğu yerin genişliğindedir. */
  width?: number
  radius?: number
}

/** İçerik gelene kadar onun yerinde duran soluk kutu. */
export function Skeleton({ height, width, radius = 14 }: Props) {
  return <div className="skeleton" style={{ height, width, borderRadius: radius }} aria-hidden />
}
