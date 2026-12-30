import type { NoticeEvent } from '../types/notice'

export type EventChange = {
  key: string
  status: 'unchanged' | 'modified' | 'added' | 'removed' | 'review'
  previous: NoticeEvent | null
  revised: NoticeEvent | null
  fields: string[]
}

const comparedFields: (keyof NoticeEvent)[] = ['date', 'startDate', 'startTime', 'endTime', 'reportingTime', 'venue', 'subject', 'branch', 'semester', 'eligibility']
const normalize = (value?: string) => (value ?? '').trim().replace(/\s+/g, ' ').toLowerCase()

export function compareNoticeEvents(original: NoticeEvent[], revised: NoticeEvent[]): EventChange[] {
  function index(events: NoticeEvent[]) {
    const map = new Map<string, NoticeEvent[]>()
    for (const event of events) {
      const key = event.eventKey?.trim()
      if (key) map.set(key, [...(map.get(key) ?? []), event])
    }
    return map
  }
  const before = index(original), after = index(revised)
  const changes: EventChange[] = []
  const keys = new Set([...before.keys(), ...after.keys()])
  const consumed = new Set<string>()
  const paperIdentity = (e: NoticeEvent) => e.paperCode && e.branch && e.semester
    ? [e.branch, e.semester, e.paperCode].map(normalize).join('|') : ''
  // A changed exam type can change the key. Surface a possible match for review.
  const removed = [...before].filter(([key, rows]) => !after.has(key) && rows.length === 1 && !rows[0].reviewIssue)
  const added = [...after].filter(([key, rows]) => !before.has(key) && rows.length === 1 && !rows[0].reviewIssue)
  // Within one notice series, a unique action can survive an audience expansion.
  const actionIdentity = (e: NoticeEvent) => e.kind !== 'exam' && e.subject
    ? [e.kind, e.subject].map(normalize).join('|') : ''
  for (const [key, rows] of removed) {
    const identity = actionIdentity(rows[0])
    if (!identity) continue
    const candidates = added.filter(([, next]) => actionIdentity(next[0]) === identity)
    if (candidates.length !== 1 || removed.filter(([, old]) => actionIdentity(old[0]) === identity).length !== 1) continue
    const [nextKey, next] = candidates[0]
    consumed.add(key); consumed.add(nextKey)
    const fields = comparedFields.filter(field => normalize(rows[0][field]) !== normalize(next[0][field]))
    changes.push({ key: nextKey, status: fields.length ? 'modified' : 'unchanged', previous: rows[0], revised: next[0], fields })
  }
  for (const [key, rows] of removed) {
    if (consumed.has(key)) continue
    const identity = paperIdentity(rows[0])
    if (!identity) continue
    const candidates = added.filter(([k, next]) => !consumed.has(k) && paperIdentity(next[0]) === identity)
    const originals = removed.filter(([, old]) => paperIdentity(old[0]) === identity)
    if (candidates.length === 1 && originals.length === 1) {
      const [nextKey, next] = candidates[0]
      consumed.add(key); consumed.add(nextKey)
      changes.push({ key: 'review:' + key, status: 'review', previous: rows[0], revised: next[0], fields: ['examType'] })
    }
  }
  for (const key of keys) {
    if (consumed.has(key)) continue
    const a = before.get(key) ?? [], b = after.get(key) ?? []
    const previous = a[0] ?? null, next = b[0] ?? null
    if (a.length > 1 || b.length > 1 || previous?.reviewIssue || next?.reviewIssue) {
      changes.push({ key, status: 'review', previous, revised: next, fields: [] })
    } else if (!previous || !next) {
      changes.push({ key, status: previous ? 'removed' : 'added', previous, revised: next, fields: [] })
    } else {
      const fields = comparedFields.filter(field => normalize(previous[field]) !== normalize(next[field]))
      changes.push({ key, status: fields.length ? 'modified' : 'unchanged', previous, revised: next, fields })
    }
  }
  // Legacy records have no reliable identity. Never pair them by date or position.
  for (const event of original.filter(e => !e.eventKey))
    changes.push({ key: '', status: 'review', previous: event, revised: null, fields: [] })
  for (const event of revised.filter(e => !e.eventKey))
    changes.push({ key: '', status: 'review', previous: null, revised: event, fields: [] })
  return changes
}

export function describeEvent(event: NoticeEvent | null) {
  if (!event) return '—'
  return [event.startDate && event.startDate !== event.date ? event.startDate + ' – ' + (event.date || 'Date unconfirmed') : event.date || 'Date unconfirmed', event.startTime && `${event.startTime}${event.endTime ? '–' + event.endTime : ''}`,
    event.reportingTime && 'Reporting ' + event.reportingTime, event.venue && 'Venue ' + event.venue].filter(Boolean).join(' · ')
}
