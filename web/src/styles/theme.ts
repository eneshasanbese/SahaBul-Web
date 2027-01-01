/** Kişinin seçtiği tema; `system`, cihazın ayarına uyar (FR-74). */
export type Theme = 'system' | 'light' | 'dark'

/** Seçim bu tarayıcıda saklanır, çıkış yapınca silinmez. public/theme.js de sayfa çizilmeden önce buradan okur. */
const THEME_KEY = 'sahabul.theme'

export function savedTheme(): Theme {
  const saved = localStorage.getItem(THEME_KEY)
  return saved === 'light' || saved === 'dark' ? saved : 'system'
}

/** Temayı saklar ve hemen uygular. */
export function selectTheme(theme: Theme) {
  if (theme === 'system') localStorage.removeItem(THEME_KEY)
  else localStorage.setItem(THEME_KEY, theme)
  // Renkleri theme.css'teki `data-theme` kuralları değiştirir
  if (theme === 'system') delete document.documentElement.dataset.theme
  else document.documentElement.dataset.theme = theme
}
