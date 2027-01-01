import type { ReactNode } from 'react'
import { phoneText } from '../format/formats'
import './person-row.css'

interface Props {
  name: string
  description?: string
  /** Açıklamanın altındaki bilgi. */
  note?: string
  /** Basınca arama uygulamasını açar. */
  phone?: string
  /** En sağdaki düğme. */
  action?: ReactNode
  testId: string
}

/** Kişinin baş harfleri, adı ve bilgisi. */
export function PersonRow({ name, description, note, phone, action, testId }: Props) {
  return (
    <div className="person" data-testid={testId}>
      <Initials name={name} />
      <div className="person-text">
        <strong>{name}</strong>
        {description !== undefined && <span>{description}</span>}
        {note !== undefined && <span>{note}</span>}
        {phone !== undefined && <a href={`tel:${phone}`}>{phoneText(phone)}</a>}
      </div>
      {action}
    </div>
  )
}

/** Yuvarlak içinde ilk ve son adın baş harfi. */
export function Initials({ name }: { name: string }) {
  return (
    <span className="person-initials" aria-hidden>
      {initialsOf(name)}
    </span>
  )
}

function initialsOf(name: string): string {
  const words = name.trim().split(/\s+/)
  const letters = words.length > 1 ? [words[0]!, words.at(-1)!] : words
  return letters.map((word) => word.charAt(0).toLocaleUpperCase('tr')).join('')
}
