import type { ReactNode } from 'react'
import './tag.css'

interface Props {
  tone: 'positive' | 'neutral' | 'negative'
  children: ReactNode
  testId?: string
}

/** Durum etiketi: "Kesinleşti", "İptal edildi" gibi. */
export function Tag({ tone, children, testId = 'tag' }: Props) {
  return (
    <span className={`tag tag-${tone}`} data-testid={testId}>
      {children}
    </span>
  )
}
