import './info-card.css'

export interface Info {
  /** Değerin test kimliği `info-<name>` olur. */
  name: string
  label: string
  value: string
  /** Gerekçe gibi, kişinin yazdığı uzun metin. */
  freeText?: boolean
}

/** Alt alta etiket ve değerler. */
export function InfoCard({ items }: { items: Info[] }) {
  return (
    <dl className="card info-card">
      {items.map(({ name, label, value, freeText }) => (
        <div key={name}>
          <dt>{label}</dt>
          <dd className={freeText ? 'info-card-free' : undefined} data-testid={`info-${name}`}>
            {value}
          </dd>
        </div>
      ))}
    </dl>
  )
}
