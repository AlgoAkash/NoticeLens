import { useEffect, useMemo, useState } from 'react'
import { Bell, CalendarDays, ChevronLeft, ChevronRight, Download } from 'lucide-react'
import type { DashboardNotice } from '../types/dashboard'
import { formatNoticeDate, localDateString } from '../utils/dashboardDates'
import { buildCampusAlerts, calendarMonth, downloadCalendar, type DateRevision } from '../utils/academicCalendar'
import type { EventOverlap } from '../utils/workspaceInsights'
import { buttonStyles } from './ui/buttonStyles'
import { filterDashboardForProfile, type StudentProfile } from '../utils/studentProfile'

const storageKey = 'noticelens.dismissed-alerts.v1'
const qaDate = import.meta.env.DEV ? import.meta.env.VITE_QA_DATE : undefined
function currentCalendarDate() {
  return qaDate && /^\d{4}-\d{2}-\d{2}$/.test(qaDate) ? new Date(qaDate + 'T12:00:00') : new Date()
}

function readDismissed(): string[] {
  try {
    if (typeof window === 'undefined') return []
    const stored: unknown = JSON.parse(window.localStorage.getItem(storageKey) ?? '[]')
    return Array.isArray(stored) ? stored.filter((id): id is string => typeof id === 'string') : []
  } catch {
    return []
  }
}

export function AlertsCalendar({ notices, profile = null, revisions, titles, revisionError, conflicts = [] }: {
  notices: DashboardNotice[]
  profile?: StudentProfile | null
  revisions: DateRevision[]
  titles: Record<string, string>
  revisionError: boolean
  conflicts?: EventOverlap[]
}) {
  const [today, setToday] = useState(currentCalendarDate)
  const todayKey = localDateString(today)
  useEffect(() => {
    const refresh = () => setToday(previous => {
      const now = currentCalendarDate()
      return localDateString(previous) === localDateString(now) ? previous : now
    })
    const timer = window.setInterval(refresh, 60000)
    document.addEventListener('visibilitychange', refresh)
    return () => { window.clearInterval(timer); document.removeEventListener('visibilitychange', refresh) }
  }, [])
  const [dismissed, setDismissed] = useState(readDismissed)
  const [showDismissed, setShowDismissed] = useState(false)
  const [showAllAlerts, setShowAllAlerts] = useState(false)
  const [selected, setSelected] = useState(todayKey)
  const [month, setMonth] = useState(() => ({ year: today.getFullYear(), month: today.getMonth() }))
  const grid = calendarMonth(month.year, month.month)
  const visibleNotices = useMemo(() => filterDashboardForProfile(notices, profile), [notices, profile])
  useEffect(() => {
    if (!profile) return
    const next = visibleNotices.filter(n => n.date >= todayKey).sort((a, b) => a.date.localeCompare(b.date))[0]
    if (!next) return
    const [year, month] = next.date.split('-').map(Number)
    setSelected(next.date)
    setMonth({ year, month: month - 1 })
  }, [visibleNotices, profile, todayKey])
  const alerts = useMemo(() => buildCampusAlerts(visibleNotices, revisions, titles, today, profile),
    [visibleNotices, revisions, titles, today, profile])
  const visibleAlerts = alerts.filter(alert => dismissed.includes(alert.id) === showDismissed)
  const monthPrefix = `${grid.year}-${String(grid.month + 1).padStart(2, '0')}`
  const monthNotices = visibleNotices.filter(notice => notice.date.startsWith(monthPrefix))
  const selectedNotices = monthNotices.filter(notice => notice.date === selected)
  const exportable = monthNotices.filter(notice => !notice.sample)
  const monthLabel = new Intl.DateTimeFormat(undefined, { month: 'long', year: 'numeric' })
    .format(new Date(grid.year, grid.month, 1))

  function updateDismissed(ids: string[]) {
    setDismissed(ids)
    try { window.localStorage.setItem(storageKey, JSON.stringify(ids)) } catch { /* Session state remains available. */ }
  }

  function moveMonth(offset: number) {
    const next = calendarMonth(grid.year, grid.month + offset)
    setMonth({ year: next.year, month: next.month })
    setSelected(next.days[0])
  }

  function goToday() {
    const now = currentCalendarDate()
    setMonth({ year: now.getFullYear(), month: now.getMonth() })
    setSelected(localDateString(now))
  }

  function goNextEvent() {
    const next = visibleNotices.filter(n => n.date > selected).sort((a, b) => a.date.localeCompare(b.date))[0]
    if (!next) return
    const [year, month] = next.date.split('-').map(Number)
    setMonth({ year, month: month - 1 })
    setSelected(next.date)
  }

  return (
    <div className="mt-8 grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.5fr)]">
      <section id="campus-alerts" className="workspace-panel space-y-4" aria-labelledby="alerts-title">
        <div className="flex items-center gap-2">
          <Bell aria-hidden="true" size={22} className="text-indigo-700" />
          <h2 id="alerts-title" className="text-xl font-semibold">Campus alerts</h2>
        </div>
        <p className="text-sm text-slate-600">In-app reminders for the next seven days and changes to reviewed dates.</p>
        {qaDate && <p role="status" className="rounded bg-amber-100 p-2 text-sm text-amber-950">QA workspace · Simulated alert date {localDateString(today)}</p>}
        {conflicts.filter(c => c.first.date >= todayKey).map(c => <p key={c.first.id + '|' + c.second.id}
          className="rounded border border-amber-400 p-3" role="status">
          Schedule conflict · {c.first.title} / {c.second.title} · {c.first.date} ·
          {' '}{c.type === 'deadline-during-exam' ? 'Deadline during exam' : c.minutes + ' minutes overlap'}
        </p>)}
        {revisionError && <p role="alert" className="text-sm text-amber-800">Revision alerts could not be loaded.</p>}
        <button type="button" className={buttonStyles('text')} onClick={() => setShowDismissed(!showDismissed)}>
          {showDismissed ? 'Show active alerts' : 'Show dismissed alerts'}
        </button>
        {visibleAlerts.length === 0 && <p className="text-sm text-slate-600">{showDismissed ? 'No dismissed alerts.' : 'No active alerts.'}</p>}
        <ul className="space-y-2">
          {(showAllAlerts ? visibleAlerts : visibleAlerts.slice(0, 12)).map(alert => (
            <li key={alert.id} className="rounded-xl border border-slate-200 p-3">
              <span className={`inline-block rounded-full px-2 py-1 text-xs font-semibold ${alert.priority === 'urgent' ? 'bg-red-100 text-red-800' : alert.priority === 'updated' ? 'bg-indigo-100 text-indigo-800' : 'bg-amber-100 text-amber-900'}`}>
                {alert.priority === 'updated' ? 'Date updated' : alert.priority === 'urgent' ? 'Urgent' : 'Soon'}
              </span>
              <h3 className="mt-2 font-semibold">{alert.title}{alert.sample && ' (sample)'}</h3>
              <p className="break-words text-sm text-slate-600">{alert.message}</p>
              <button type="button" className={buttonStyles('text', 'mt-2')} onClick={() =>
                updateDismissed(showDismissed ? dismissed.filter(id => id !== alert.id) : [...dismissed, alert.id])}>
                {showDismissed ? 'Restore alert' : 'Dismiss alert'}
              </button>
            </li>
          ))}
        </ul>
        {visibleAlerts.length > 12 && <button type="button" className={buttonStyles('text')} onClick={() => setShowAllAlerts(!showAllAlerts)}>{showAllAlerts ? 'Show fewer alerts' : 'Show all alerts'}</button>}
      </section>
      <section id="academic-calendar" className="workspace-panel space-y-4" aria-labelledby="calendar-title">
        <div className="flex items-center gap-2">
          <CalendarDays aria-hidden="true" size={22} className="text-indigo-700" />
          <h2 id="calendar-title" className="text-xl font-semibold">Academic calendar</h2>
        </div>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <button type="button" aria-label="Previous month" onClick={() => moveMonth(-1)} className={buttonStyles('icon')}><ChevronLeft size={18} /></button>
          <h3 className="font-semibold" aria-live="polite">{monthLabel}</h3>
          <button type="button" aria-label="Next month" onClick={() => moveMonth(1)} className={buttonStyles('icon')}><ChevronRight size={18} /></button>
          <button type="button" onClick={goToday} className={buttonStyles('secondary')}>Today</button>
          <button type="button" onClick={goNextEvent} disabled={!visibleNotices.some(n => n.date > selected)}
            className={buttonStyles('secondary')}>Next matching date</button>
        </div>
        {profile && <p className="text-sm text-slate-600">Showing dates for your student profile.</p>}
        <div className="grid grid-cols-7 gap-1" aria-label="Calendar days">
          {['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map(day => <span key={day} className="text-center text-xs font-semibold text-slate-500">{day}</span>)}
          {Array.from({ length: grid.offset }, (_, index) => <span key={`blank-${index}`} aria-hidden="true" />)}
          {grid.days.map(date => {
            const count = monthNotices.filter(notice => notice.date === date).length
            return (
              <button key={date} type="button" aria-label={`${formatNoticeDate(date)}, ${count} events`}
                aria-pressed={selected === date} aria-current={date === todayKey ? 'date' : undefined}
                onClick={() => setSelected(date)}
                className={buttonStyles('calendar')}>
                {Number(date.slice(-2))}{count > 0 && <span aria-hidden="true" className="mx-auto block size-1.5 rounded-full bg-current" />}
              </button>
            )
          })}
        </div>
        <div aria-live="polite" className="space-y-2 border-t border-slate-200 pt-3">
          <h4 className="font-semibold">{formatNoticeDate(selected)}</h4>
          {selectedNotices.length === 0 && <p className="text-sm text-slate-600">No events on this day.</p>}
          {selectedNotices.map(notice => (
            <div key={notice.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-slate-50 p-3">
              <span className="text-sm">{notice.title} · {notice.kind}{notice.sample && ' (sample)'}</span>
              {!notice.sample && <button type="button" className={buttonStyles('text')}
                onClick={() => downloadCalendar([notice], 'noticelens-event.ics')}>Export event</button>}
            </div>
          ))}
        </div>
        <button type="button" disabled={!exportable.length} onClick={() => downloadCalendar(exportable, 'noticelens-month.ics')}
          className={buttonStyles('secondary')}>
          <Download aria-hidden="true" size={16} /> Export month (.ics)
        </button>
      </section>
    </div>
  )
}
