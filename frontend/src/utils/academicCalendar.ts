import type { DashboardNotice } from '../types/dashboard'
import { compareNoticeDates } from './revisionDates'
import { daysUntil, localDateString } from './dashboardDates'

export type DateRevision = {
  noticeId: string
  number: number
  previousEvents: { date: string; kind: string }[]
  currentEvents: { date: string; kind: string }[]
}

export type CampusAlert = {
  id: string
  title: string
  message: string
  priority: 'urgent' | 'soon' | 'updated'
  date?: string
  sample?: boolean
}

export function buildCampusAlerts(
  notices: DashboardNotice[], revisions: DateRevision[], titles: Record<string, string>, today = new Date(),
): CampusAlert[] {
  const alerts: CampusAlert[] = []
  for (const notice of notices) {
    const days = daysUntil(notice.date, today)
    if (!Number.isFinite(days) || days < 0 || days > 7) continue
    const window = days === 0 ? 'today' : days <= 3 ? 'urgent' : 'soon'
    const timing = days === 0 ? 'today' : `in ${days} day${days === 1 ? '' : 's'}`
    alerts.push({
      id: `reminder:${notice.id}:${notice.date}:${window}`,
      title: notice.title,
      message: `${notice.kind === 'exam' ? 'Exam' : 'Deadline'} ${timing}`,
      priority: window === 'soon' ? 'soon' : 'urgent',
      date: notice.date,
      sample: notice.sample,
    })
  }
  for (const revision of revisions) {
    const changes = compareNoticeDates(revision.previousEvents, revision.currentEvents)
    if (!changes.length || !titles[revision.noticeId]) continue
    const message = changes.map(change => {
      const subjects = change.to ? [...new Set(notices.filter(n => n.id.startsWith(revision.noticeId + '-') &&
        n.date === change.to && n.kind === change.kind && n.title !== titles[revision.noticeId]).map(n => n.title))] : []
      const names = subjects.length ? ' · ' + subjects.slice(0, 3).join(', ') + (subjects.length > 3 ? ` +${subjects.length - 3} more` : '') : ''
      if (change.from && change.to) return `${change.kind}: ${change.from} → ${change.to}` + names
      return (change.to ? `${change.kind} added: ${change.to}` : `${change.kind} removed: ${change.from}`) + names
    }).join('; ')
    alerts.push({ id: `revision:${revision.noticeId}:${revision.number}`,
      title: titles[revision.noticeId], message, priority: 'updated' })
  }
  const rank = { urgent: 0, updated: 1, soon: 2 }
  return alerts.sort((a, b) => rank[a.priority] - rank[b.priority] ||
    (a.date ?? '').localeCompare(b.date ?? '') || a.id.localeCompare(b.id))
}

export function calendarMonth(year: number, month: number) {
  const first = new Date(year, month, 1)
  const count = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate()
  return {
    year: first.getFullYear(), month: first.getMonth(), offset: first.getDay(),
    days: Array.from({ length: count }, (_, index) => localDateString(new Date(first.getFullYear(), first.getMonth(), index + 1))),
  }
}

function escapeCalendarText(value: string) {
  return value.replace(/\\/g, '\\\\').replace(/\r\n|\r|\n/g, '\\n').replace(/;/g, '\\;').replace(/,/g, '\\,')
}

export function calendarFile(notices: DashboardNotice[], now = new Date()): string {
  const stamp = now.toISOString().replace(/[-:]/g, '').replace(/\.\d{3}Z$/, 'Z')
  const lines = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//NoticeLens//Campus Calendar//EN', 'CALSCALE:GREGORIAN']
  for (const notice of notices) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(notice.date)) continue
    const start = new Date(notice.date + 'T00:00:00Z')
    if (!Number.isFinite(start.getTime()) || start.toISOString().slice(0, 10) !== notice.date) continue
    const end = new Date(start)
    end.setUTCDate(end.getUTCDate() + 1)
    lines.push('BEGIN:VEVENT', `UID:${encodeURIComponent(notice.id)}@noticelens.local`,
      `DTSTAMP:${stamp}`, `DTSTART;VALUE=DATE:${notice.date.replace(/-/g, '')}`,
      `DTEND;VALUE=DATE:${end.toISOString().slice(0, 10).replace(/-/g, '')}`,
      `SUMMARY:${escapeCalendarText(notice.title)}`,
      `DESCRIPTION:${escapeCalendarText(notice.kind + ' · Source: ' + notice.source)}`, 'END:VEVENT')
  }
  return [...lines, 'END:VCALENDAR', ''].join('\r\n')
}

export function downloadCalendar(notices: DashboardNotice[], filename: string) {
  const url = URL.createObjectURL(new Blob([calendarFile(notices)], { type: 'text/calendar;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
