import { useState, type ReactNode } from 'react'
import type { ReviewedNotice } from './ReviewedNotices'

export type Filters = { query: string; branch: string; semester: string; category: string; from: string; to: string }
const empty: Filters = { query: '', branch: '', semester: '', category: '', from: '', to: '' }
type SelectField = 'branch' | 'semester' | 'category'
const normalize = (value: string) => value.trim().toLowerCase()

function field(notice: ReviewedNotice, labels: string[]) {
  return notice.details.find(d => labels.includes(normalize(d.label)) && d.value.trim())?.value.trim() || ''
}

function values(notice: ReviewedNotice) {
  const category = field(notice, ['category'])
  return {
    branch: field(notice, ['branch', 'department']),
    semester: field(notice, ['semester']),
    category: category ? [category] : Array.from(new Set(notice.events.map(e => e.kind === 'exam' ? 'Exam' : e.kind === 'deadline' ? 'Deadline' : 'General'))),
  }
}

export function filterNotices(notices: ReviewedNotice[], filters: Filters) {
  return notices.filter(notice => {
    const value = values(notice)
    const haystack = normalize([notice.title, notice.text, notice.source, ...notice.details.map(d => d.value), ...notice.events.map(e => e.date)].join(' '))
    return haystack.includes(normalize(filters.query)) &&
      (!filters.branch || normalize(value.branch) === normalize(filters.branch)) &&
      (!filters.semester || normalize(value.semester) === normalize(filters.semester)) &&
      (!filters.category || value.category.some(c => normalize(c) === normalize(filters.category))) &&
      (!(filters.from || filters.to) || notice.events.some(e => (!filters.from || e.date >= filters.from) && (!filters.to || e.date <= filters.to)))
  })
}

export function NoticeFilters({ notices, children }: { notices: ReviewedNotice[]; children: (visible: ReviewedNotice[]) => ReactNode }) {
  const [filters, setFilters] = useState<Filters>(empty)
  const fields: SelectField[] = ['branch', 'semester', 'category']
  const update = (key: keyof Filters, value: string) => setFilters(old => ({ ...old, [key]: value }))
  const options = (key: SelectField) => Array.from(new Set(notices.flatMap(n => key === 'category' ? values(n).category : [values(n)[key]]).filter(Boolean))).sort()
  const visible = filterNotices(notices, filters)
  return (
    <section className="workspace-panel mt-8 space-y-3" aria-label="Filter notices">
      <h2 className="text-xl font-semibold">Search and filter notices</h2>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        <label>Search notices<input className="block w-full rounded border p-2" type="search" value={filters.query} onChange={e => update('query', e.target.value)} placeholder="Title, source or text" /></label>
        {fields.map(key => (
          <label key={key} className="capitalize">{key}
            <select className="block w-full rounded border p-2" value={filters[key]} onChange={e => update(key, e.target.value)}>
              <option value="">All {key === 'branch' ? 'branches' : key === 'category' ? 'categories' : 'semesters'}</option>
              {options(key).map(value => <option key={value} value={value}>{value}</option>)}
            </select>
          </label>
        ))}
        <label>From date<input type="date" className="block w-full rounded border p-2" value={filters.from} onChange={e => update('from', e.target.value)} /></label>
        <label>To date<input type="date" className="block w-full rounded border p-2" value={filters.to} onChange={e => update('to', e.target.value)} /></label>
      </div>
      <button type="button" className="rounded border px-3 py-2" onClick={() => setFilters(empty)}>Clear filters</button>
      <p role="status">{visible.length} of {notices.length} notices</p>
      {children(visible)}
    </section>
  )
}
