import { useState } from 'react'
import { ScanLine } from 'lucide-react'
import { AnimatedThemeToggler } from '@/components/ui/animated-theme-toggler'
import { buttonStyles } from './ui/buttonStyles'
import { applyTheme, preferredTheme, type Theme } from '../utils/theme'

export function PageHeader() {
  const [theme, setTheme] = useState<Theme>(preferredTheme)
  function changeTheme(next: Theme) {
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
          <a className={buttonStyles('nav')} href="#dashboard-title">Dashboard</a>
          <a className={buttonStyles('nav')} href="#campus-alerts">Alerts</a>
          <a className={buttonStyles('nav')} href="#academic-calendar">Calendar</a>
          <a className={buttonStyles('nav')} href="#saved-notices">Notices</a>
          <a className={buttonStyles('nav')} href="#notice-upload-title">Upload</a>
          <a className={buttonStyles('nav')} href="#student-profile">Profile</a>
          <AnimatedThemeToggler theme={theme} onThemeChange={changeTheme}
            className={buttonStyles('icon')} />
        </nav>
      </div>
    </header>
  )
}
