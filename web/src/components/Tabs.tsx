import './tabs.css'

interface Props<T extends string> {
  label: string
  tabs: { value: T; label: string }[]
  value: T
  onChange: (value: T) => void
}

/** Sayfanın başlığı altındaki sekme çubuğu. */
export function Tabs<T extends string>({ label, tabs, value, onChange }: Props<T>) {
  return (
    <div className="tabs" role="tablist" aria-label={label}>
      {tabs.map((tab) => (
        <button
          key={tab.value}
          type="button"
          role="tab"
          aria-selected={tab.value === value}
          className="tab"
          onClick={() => onChange(tab.value)}
          data-testid={`tab-${tab.value}`}
        >
          {tab.label}
        </button>
      ))}
    </div>
  )
}
