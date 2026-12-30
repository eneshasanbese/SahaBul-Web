import { Search } from 'lucide-react'
import './search-field.css'

interface Props {
  /** Boşken görünen ipucu; alanın erişilebilir adı da budur. */
  label: string
  value: string
  onChange: (text: string) => void
}

/** Listenin üstündeki arama alanı. Gecikmeli arama için `useSearchText` ile kullanılır. */
export function SearchField({ label, value, onChange }: Props) {
  return (
    <div className="search-box">
      <Search size={18} aria-hidden />
      <input
        type="search"
        enterKeyHint="search"
        placeholder={label}
        aria-label={label}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        data-testid="search"
      />
    </div>
  )
}
