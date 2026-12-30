import { useEffect, useMemo, useState } from 'react'
import type { DashboardNotice } from '../types/dashboard'
import type { ReviewedNotice } from '../types/notice'
import type { DateRevision } from '../utils/academicCalendar'
import { eventClass, searchEvents, weeklyEvents, type EventOverlap } from '../utils/workspaceInsights'
import { profileQuery, searchCards, type SearchEvent, type DocumentSeries, type DocumentVersion } from '../utils/workspaceApi'
import type { StudentProfile } from '../utils/studentProfile'
import { completionKey, readCompletedDates, writeCompletedDates } from '../utils/completedDates'
import { SourceViewer } from './SourceViewer'
import { buttonStyles } from './ui/buttonStyles'

function DocumentHistory({ document }: { document: DocumentSeries }) {
  const [versions, setVersions] = useState<DocumentVersion[]>(document.versions)
  const [error, setError] = useState(false)
  async function load() {
    try {
      const response = await fetch('/api/workspace/documents/' + document.id)
      if (!response.ok) throw new Error()
      setVersions(await response.json())
      setError(false)
    } catch { setError(true) }
  }
  return <details onToggle={e => { if (e.currentTarget.open) void load() }}>
    <summary className="font-semibold">{document.title} · PDF history</summary>
    {error && <p role="alert">Could not refresh PDF history.</p>}
    {versions.map(v => <p key={v.versionNumber}>
      <a className="underline" href={'/api/workspace/documents/' + document.id + '/versions/' + v.versionNumber + '/pdf'} target="_blank" rel="noreferrer">Version {v.versionNumber} · {v.filename}</a>
    </p>)}
  </details>
}

export function WorkspaceInsights({ notices, saved, revisions, profile, conflicts, conflictError }: {
  notices: DashboardNotice[]; saved: ReviewedNotice[]; revisions: DateRevision[]; profile: StudentProfile | null; conflicts: EventOverlap[]; conflictError: boolean
}) {
  const [query, setQuery] = useState('')
  const [category, setCategory] = useState('All')
  const [source, setSource] = useState<DashboardNotice | null>(null)
  const [documents, setDocuments] = useState<DocumentSeries[]>([])
  const [libraryError, setLibraryError] = useState(false)
  const [indexed, setIndexed] = useState<SearchEvent[] | null>(null)
  const [searchError, setSearchError] = useState(false)
  const [completed, setCompleted] = useState<string[]>(readCompletedDates)
  useEffect(() => {
    const sync = () => setCompleted(readCompletedDates())
    window.addEventListener('storage', sync)
    window.addEventListener('noticelens-completion', sync)
    return () => { window.removeEventListener('storage', sync); window.removeEventListener('noticelens-completion', sync) }
  }, [])
  useEffect(() => {
    let active = true
    const load = () => fetch('/api/workspace/documents').then(r => {
      if (!r.ok) throw new Error()
      return r.json()
    }).then(data => { if (active) { setDocuments(data); setLibraryError(false) } })
      .catch(() => { if (active) setLibraryError(true) })
    void load()
    window.addEventListener('reviewed-notice-saved', load)
    return () => { active = false; window.removeEventListener('reviewed-notice-saved', load) }
  }, [])
  const scope = profileQuery(profile).toString()
  useEffect(() => {
    let active = true
    setIndexed(null)
    setSearchError(false)
    fetch('/api/workspace/events?' + scope).then(response => {
      if (!response.ok) throw new Error()
      return response.json() as Promise<SearchEvent[]>
    }).then(data => { if (active) setIndexed(data) })
      .catch(() => { if (active) setSearchError(true) })
    return () => { active = false }
  }, [scope, saved])
  const results = useMemo(() => {
    const candidates = indexed ? searchCards(indexed, notices) : notices
    // Indexed events must still respect the student's selected subjects.
    const visible = profile ? candidates.filter(c => notices.some(n => n.id === c.id)) : candidates
    return searchEvents(visible, query, category)
  }, [indexed, notices, profile, query, category])
  const overlaps = conflicts
  const weekly = weeklyEvents(notices)
  const recent = new Set(revisions.filter(r => r.createdAt && Date.now() - Date.parse(r.createdAt) >= 0
    && Date.now() - Date.parse(r.createdAt) < 7 * 86400000).map(r => r.noticeId))
  const revised = notices.filter(n => n.noticeId && recent.has(n.noticeId) && n.updated)
  const tasks = weekly.upcoming.filter(n => eventClass(n) === 'Deadline' && !n.sample)
  const quality = saved.reduce((sum, n) => sum + n.events.filter(e => e.reviewIssue).length, 0)
  function toggle(n: DashboardNotice) {
    const key = completionKey(n)
    const next = completed.includes(key) ? completed.filter(k => k !== key) : [...completed, key]
    if (writeCompletedDates(next)) {
      setCompleted(next)
      window.dispatchEvent(new Event('noticelens-completion'))
    }
  }
  return <div className="mt-8 space-y-5">
    <section className="workspace-panel space-y-3" aria-label="Search events">
      <h2 className="text-xl font-semibold">Search events</h2>
      <div className="flex flex-wrap gap-3">
        <input aria-label="Search events" placeholder="Subject, code, branch or source" value={query}
          onChange={e => setQuery(e.target.value)} className="rounded border p-2" />
        <select aria-label="Event classification" value={category} onChange={e => setCategory(e.target.value)} className="rounded border p-2">
          {['All', 'Exam', 'Interview', 'Workshop', 'Scheduled', 'Deadline', 'Other'].map(c => <option key={c}>{c}</option>)}
        </select>
        <button className={buttonStyles('secondary')} onClick={() => { setQuery(''); setCategory('All') }}>Clear search</button>
      </div>
      {searchError && <p role="alert">Search index unavailable. Showing saved events.</p>}
      <p>{results.length} matching events</p>
      <ul className="space-y-2">{results.slice(0, 50).map(n => <li key={n.id}>
        <button className={buttonStyles('text')} onClick={() => setSource(n)}>{n.title}</button> · {eventClass(n)} · {n.date}
      </li>)}</ul>
      {results.length > 50 && <p>Refine your search to see more results.</p>}
    </section>
    <section className="workspace-panel space-y-3">
      <h2 className="text-xl font-semibold">Schedule conflicts</h2>
      <p>Overlapping events and submission cutoffs during exams for the same audience.</p>
      {conflictError && <p role="alert">Server conflict checks are unavailable. Showing local checks.</p>}
      {!overlaps.length && <p>No confirmed overlaps found.</p>}
      <ul>{overlaps.map(({ first, second, minutes, type }) => <li key={first.id + second.id} className="my-2 rounded border p-3">
        <strong>{first.date} · {type === 'deadline-during-exam' ? 'Deadline falls during exam' : minutes + ' minutes overlap'}</strong>
        {[first, second].map(n => <div key={n.id}>
          <button className={buttonStyles('text')} onClick={() => setSource(n)}>{n.title}</button> · {type === 'deadline-during-exam' && n.id === second.id
            ? 'Cutoff ' + (n.endTime || n.startTime) : n.startTime + '–' + n.endTime} · View source
        </div>)}
      </li>)}</ul>
    </section>
    <section className="workspace-panel space-y-3">
      <h2 className="text-xl font-semibold">Student action checklist</h2>
      {!tasks.length && <p>No deadlines in the next seven days.</p>}
      {tasks.map(n => <label key={n.id} className="block">
        <input type="checkbox" checked={completed.includes(completionKey(n))} onChange={() => toggle(n)} /> {n.title} · {n.date}
      </label>)}
    </section>
    <section className="workspace-panel space-y-3">
      <h2 className="text-xl font-semibold">Weekly digest</h2>
      <p>{weekly.upcoming.length} events in the next seven days · {revised.length} events revised in the past week</p>
      <h3 className="font-semibold">Upcoming deadlines</h3>
      {tasks.length ? tasks.map(n => <p key={n.id}>{n.date} · {n.title}</p>) : <p>No upcoming deadlines.</p>}
      <h3 className="font-semibold">Recently revised</h3>
      {revised.length ? revised.map(n => <p key={n.id}>{n.date} · {n.title}</p>) : <p>No recent revisions.</p>}
    </section>
    <section className="workspace-panel space-y-3">
      <h2 className="text-xl font-semibold">Document library</h2>
      {libraryError && <p role="alert">Could not load the document library.</p>}
      {!documents.length && !libraryError && <p>Saved PDF notices will appear here.</p>}
      {documents.map(d => <article key={d.id} className="rounded border p-3"><DocumentHistory document={d} /></article>)}
    </section>
    {source && <SourceViewer notice={source} onClose={() => setSource(null)} />}
    <span className="sr-only">{quality} saved events need review</span>
  </div>
}
