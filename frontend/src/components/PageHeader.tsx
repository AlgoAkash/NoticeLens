import { useState } from 'react'
import { Moon, ScanLine, Sun } from 'lucide-react'
import { applyTheme, preferredTheme, type Theme } from '../utils/theme'

export function PageHeader() {
  const [theme, setTheme] = useState<Theme>(preferredTheme)
  function toggleTheme() {
    const next = theme === 'dark' ? 'light' : 'dark'
    applyTheme(next, true)
    setTheme(next)
  }
  return (
    <header className="sticky top-0 z-20 border-b border-indigo-100 bg-white/95 backdrop-blur">
      <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-3 px-5 py-3 sm:px-8">
        <a href="#dashboard-title" className="flex items-center gap-3 text-slate-950">
          <span className="grid size-10 place-items-center rounded-xl bg-indigo-600 text-white shadow-sm"><ScanLine size={23} aria-hidden="true" /></span>
          <span><span className="block text-xl font-bold tracking-tight">NoticeLens</span>
            <span className="block text-xs font-medium text-slate-500">Campus workspace</span></span>
        </a>
        <nav aria-label="Main navigation" className="flex flex-wrap gap-1 text-sm font-semibold text-slate-600">
          <a className="rounded-lg px-3 py-2 hover:bg-indigo-50 hover:text-indigo-700" href="#dashboard-title">Dashboard</a>
          <a className="rounded-lg px-3 py-2 hover:bg-indigo-50 hover:text-indigo-700" href="#campus-alerts">Alerts</a>
          <a className="rounded-lg px-3 py-2 hover:bg-indigo-50 hover:text-indigo-700" href="#academic-calendar">Calendar</a>
          <a className="rounded-lg px-3 py-2 hover:bg-indigo-50 hover:text-indigo-700" href="#saved-notices">Notices</a>
          <a className="rounded-lg px-3 py-2 hover:bg-indigo-50 hover:text-indigo-700" href="#notice-upload-title">Upload</a>
          <button type="button" onClick={toggleTheme} aria-label="Dark mode" aria-pressed={theme === 'dark'}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-300 px-3 py-2">
            {theme === 'dark' ? <Sun aria-hidden="true" size={17} /> : <Moon aria-hidden="true" size={17} />}
            {theme === 'dark' ? 'Light mode' : 'Dark mode'}
          </button>
        </nav>
      </div>
    </header>
  )
}
