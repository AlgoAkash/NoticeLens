import { buttonStyles } from './ui/buttonStyles'
import { useState, type ReactNode } from 'react'
import type { ReviewedNotice, NoticeEvent } from './ReviewedNotices'

export type Filters = { query: string; branch: string; semester: string; category: string; from: string; to: string; subject?: string }
const empty: Filters = { query: '', branch: '', semester: '', category: '', from: '', to: '', subject: '' }
type SelectField = 'branch' | 'semester' | 'category' | 'subject'
const normalize = (value: string) => value.trim().toLowerCase()

function field(notice: ReviewedNotice, labels: string[]) {
  return notice.details.find(d => labels.includes(normalize(d.label)) && d.value.trim())?.value.trim() || ''
}
function eventValue(notice: ReviewedNotice, event: NoticeEvent, key: SelectField) {
  // Structured events own their audience. Legacy date-only records may use notice details.
  if (event.eventKey && !event.eventKey.startsWith('legacy|')) {
    if (key === 'category') return event.category || (event.kind === 'exam' ? 'Exam' : event.kind === 'deadline' ? 'Deadline' : 'General')
    return event[key] || ''
  }
  if (key === 'subject') return event.subject || field(notice, ['course', 'course name', 'subject'])
  if (key === 'branch') return event.branch || field(notice, ['branch', 'department'])
  if (key === 'semester') return event.semester || field(notice, ['semester'])
  return event.category || field(notice, ['category']) || (event.kind === 'exam' ? 'Exam' : event.kind === 'deadline' ? 'Deadline' : 'General')
}
function matchesEvent(notice: ReviewedNotice, event: NoticeEvent, filters: Filters) {
  return (['branch', 'semester', 'category', 'subject'] as const).every(key =>
    !filters[key] || normalize(eventValue(notice, event, key)) === normalize(filters[key] ?? '')) &&
    (!filters.from || event.date >= filters.from) && (!filters.to || event.date <= filters.to)
}
export function filterNotices(notices: ReviewedNotice[], filters: Filters) {
  return notices.filter(notice => {
    const haystack = normalize([notice.title, notice.text, notice.source, ...notice.details.map(d => d.value),
      ...notice.events.flatMap(e => [e.date, e.subject ?? '', e.paperCode ?? '', e.branch ?? '', e.semester ?? '', e.category ?? ''])].join(' '))
    const hasFilters = Boolean(filters.branch || filters.semester || filters.category || filters.subject || filters.from || filters.to)
    const placeholder: NoticeEvent = { date: '', kind: 'date' }
    return haystack.includes(normalize(filters.query)) &&
      (!hasFilters || (notice.events.length ? notice.events.some(e => matchesEvent(notice, e, filters)) : matchesEvent(notice, placeholder, filters)))
  })
}

export function NoticeFilters({ notices, children }: { notices: ReviewedNotice[]; children: (visible: ReviewedNotice[]) => ReactNode }) {
  const [filters, setFilters] = useState<Filters>(empty)
  const fields: SelectField[] = ['branch', 'semester', 'category', 'subject']
  const update = (key: keyof Filters, value: string) => setFilters(old => ({ ...old, [key]: value }))
  const options = (key: SelectField) => Array.from(new Set(notices.flatMap(n =>
    (n.events.length ? n.events : [{ date: '', kind: 'date' }]).map(e => eventValue(n, e, key))).filter(Boolean))).sort()
  const visible = filterNotices(notices, filters)
  return (
    <section className="workspace-panel mt-8 space-y-3" aria-label="Filter notices">
      <h2 className="text-xl font-semibold">Search and filter notices</h2>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        <label>Search notices<input className="block w-full rounded border p-2" type="search" value={filters.query} onChange={e => update('query', e.target.value)} placeholder="Title, source or text" /></label>
        {fields.map(key => (
          <label key={key} className="capitalize">{key}
            <select className="block w-full rounded border p-2" value={filters[key] ?? ''} onChange={e => update(key, e.target.value)}>
              <option value="">All {key === 'branch' ? 'branches' : key === 'category' ? 'categories' : key + 's'}</option>
              {options(key).map(value => <option key={value} value={value}>{value}</option>)}
            </select>
          </label>
        ))}
        <label>From date<input type="date" className="block w-full rounded border p-2" value={filters.from} onChange={e => update('from', e.target.value)} /></label>
        <label>To date<input type="date" className="block w-full rounded border p-2" value={filters.to} onChange={e => update('to', e.target.value)} /></label>
      </div>
      <button type="button" className={buttonStyles('secondary')} onClick={() => setFilters(empty)}>Clear filters</button>
      <p role="status">{visible.length} of {notices.length} notices</p>
      {children(visible.map(notice => (filters.branch || filters.semester || filters.category || filters.subject || filters.from || filters.to)
        ? { ...notice, events: notice.events.filter(event => matchesEvent(notice, event, filters)) }
        : notice))}
    </section>
  )
}
