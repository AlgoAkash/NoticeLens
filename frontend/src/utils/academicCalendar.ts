import type { DashboardNotice } from '../types/dashboard'
import { compareNoticeEvents, describeEvent } from './revisionDates'
import type { NoticeEvent } from '../types/notice'
import { filterDashboardForProfile, revisionEventMatchesProfile, type StudentProfile } from './studentProfile'
import { daysUntil, localDateString } from './dashboardDates'
import { eventClass } from './workspaceInsights'

export type DateRevision = {
  createdAt?: string
  noticeId: string
  number: number
  previousEvents: NoticeEvent[]
  currentEvents: NoticeEvent[]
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
  profile: StudentProfile | null = null,
): CampusAlert[] {
  const alerts: CampusAlert[] = []
  for (const notice of filterDashboardForProfile(notices, profile)) {
    const days = daysUntil(notice.date, today)
    if (!Number.isFinite(days) || days < 0 || days > 7) continue
    const window = days === 0 ? 'today' : days <= 3 ? 'urgent' : 'soon'
    const timing = days === 0 ? 'today' : `in ${days} day${days === 1 ? '' : 's'}`
    alerts.push({
      id: `reminder:${notice.id}:${notice.date}:${window}`,
      title: notice.title,
      message: `${eventClass(notice) === 'Workshop' || /session/i.test(notice.category ?? '') ? 'Session' : eventClass(notice) === 'Other' ? notice.category || 'Event' : eventClass(notice)} ${timing} · ${notice.date}${notice.startTime ? ' · ' + notice.startTime + (notice.endTime ? '–' + notice.endTime : '') : ''}`,
      priority: window === 'soon' ? 'soon' : 'urgent',
      date: notice.date,
      sample: notice.sample,
    })
  }
  for (const revision of revisions) {
    const changes = compareNoticeEvents(revision.previousEvents, revision.currentEvents)
    for (const change of changes) {
      if (change.status === 'unchanged') continue
      if (profile && ![change.previous, change.revised].some(event => event && revisionEventMatchesProfile(event, profile))) continue
      const event = change.revised ?? change.previous
      alerts.push({ id: `revision:${revision.noticeId}:${revision.number}:${change.key || 'unknown'}`,
        title: event?.subject || titles[revision.noticeId] || 'Campus notice',
        message: change.status === 'review' ? 'Revision needs review' :
          `${change.status}: ${describeEvent(change.previous)} → ${describeEvent(change.revised)}`,
        priority: 'updated' })
    }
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
    const timed = /^([01]\d|2[0-3]):[0-5]\d(?::[0-5]\d)?$/
    const utc = (date: string, time: string) => new Date(date + 'T' + time + (time.length === 5 ? ':00' : '') + '+05:30')
      .toISOString().replace(/[-:]/g, '').replace(/\.\d{3}Z$/, 'Z')
    const rangeStart = notice.startDate && /^\d{4}-\d{2}-\d{2}$/.test(notice.startDate) &&
      notice.startDate <= notice.date && Number.isFinite(Date.parse(notice.startDate)) ? notice.startDate : notice.date
    const timing = notice.startTime && timed.test(notice.startTime)
      ? [`DTSTART:${utc(rangeStart, notice.startTime)}`, ...(notice.endTime && timed.test(notice.endTime) && (rangeStart < notice.date || notice.endTime > notice.startTime) ? [`DTEND:${utc(notice.date, notice.endTime)}`] : [])]
      : [`DTSTART;VALUE=DATE:${rangeStart.replace(/-/g, '')}`, `DTEND;VALUE=DATE:${end.toISOString().slice(0, 10).replace(/-/g, '')}`]
    lines.push('BEGIN:VEVENT', `UID:${encodeURIComponent(notice.id)}@noticelens.local`,
      `DTSTAMP:${stamp}`, ...timing,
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
