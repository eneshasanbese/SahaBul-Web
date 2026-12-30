import './spinner.css'

/** Rengini bulunduğu yerin yazı renginden alır. */
export function Spinner({ size = 24 }: { size?: number }) {
  return <span className="spinner" style={{ width: size, height: size }} role="status" aria-label="Yükleniyor" />
}
