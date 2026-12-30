export type Theme = 'light' | 'dark'
const key = 'noticelens.theme'

export function preferredTheme(): Theme {
  try {
    const stored = window.localStorage.getItem(key)
    if (stored === 'light' || stored === 'dark') return stored
  } catch { /* Use the system preference when storage is unavailable. */ }
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

export function applyTheme(theme: Theme, persist = false) {
  document.documentElement.dataset.theme = theme
  document.documentElement.classList.toggle('dark', theme === 'dark')
  document.documentElement.style.colorScheme = theme
  if (persist) {
    try { window.localStorage.setItem(key, theme) } catch { /* Theme still applies for this session. */ }
  }
}
