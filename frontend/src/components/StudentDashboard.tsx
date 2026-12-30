import { buttonStyles } from './ui/buttonStyles'
import { useEffect, useState } from 'react'
import { CalendarDays, Check, ClipboardList, GraduationCap, Link2 } from 'lucide-react'
import type { DashboardNotice } from '../types/dashboard'
import { daysUntil, formatNoticeDate, urgencyFor } from '../utils/dashboardDates'
import { SourceViewer } from './SourceViewer'
import { completedDatesStorageKey, completionKey, groupDashboardDates, readCompletedDates, writeCompletedDates } from '../utils/completedDates'
function NoticeCard({ notice, onSource, completed = false, onToggle }: {
  notice: DashboardNotice; onSource: (notice: DashboardNotice) => void; completed?: boolean; onToggle?: (notice: DashboardNotice) => void
}) {
  const days = daysUntil(notice.date)
  const urgency = urgencyFor(days)
  const Icon = notice.kind === 'exam' ? GraduationCap : ClipboardList
  const timing = days < 0 ? 'Past date' : days === 0 ? 'Today' : 'In ' + days + (days === 1 ? ' day' : ' days')
  return (
    <article className={'notice-card flex flex-col rounded-xl border border-slate-200 bg-white p-5 shadow-sm' + (completed ? ' opacity-75' : '')}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="inline-flex items-center gap-2 text-sm font-medium text-slate-600">
          <Icon aria-hidden="true" size={17} />{notice.category || (notice.kind === 'exam' ? 'Exam' : notice.kind === 'deadline' ? 'Deadline' : 'General date')}
        </span>
        <div className="flex items-center gap-2">
          <span className={'rounded-full px-2.5 py-1 text-xs font-semibold ' + (completed ? 'bg-emerald-100 text-emerald-800' : urgency.style)}>{completed ? 'Completed' : urgency.label}</span>
          {onToggle && <button type="button" className={buttonStyles('icon', completed ? 'text-emerald-700' : '')} aria-pressed={completed}
            aria-label={(completed ? 'Undo completion for ' : 'Mark completed: ') + notice.title + ' ' + notice.date}
            title={completed ? 'Undo completion' : 'Mark completed'} onClick={() => onToggle(notice)}>
            <Check size={16} aria-hidden="true" />
          </button>}
        </div>
      </div>
      <h3 className="mt-4 text-lg font-semibold text-slate-900">{notice.title}</h3>
      {(notice.paperCode || notice.examType) && <div className="mt-2 flex flex-wrap gap-2">
        {notice.paperCode && <span className="rounded-md bg-indigo-100 px-2 py-1 text-xs font-semibold text-indigo-800">{notice.paperCode}</span>}
        {notice.examType && <span className="rounded-md bg-slate-100 px-2 py-1 text-xs text-slate-700">{notice.examType}</span>}
      </div>}
      <p className="mt-3 flex items-center gap-2 text-sm text-slate-700">
        <CalendarDays aria-hidden="true" size={17} />
        <time dateTime={notice.date}>{formatNoticeDate(notice.date)}</time>
        <span className="text-slate-500">{timing}</span>
      </p>
      {(notice.branch || notice.semester) && <p className="mt-2 text-sm text-slate-600">{[notice.branch && 'Branch ' + notice.branch, notice.semester && 'Semester ' + notice.semester].filter(Boolean).join(' · ')}</p>}
      {notice.eligibility && <p className="mt-1 text-sm text-slate-600">Eligibility · {notice.eligibility}</p>}
      {notice.startDate ? <p className="text-sm">Window · {formatNoticeDate(notice.startDate)}{notice.startTime && ' ' + notice.startTime} – {formatNoticeDate(notice.date)}{notice.endTime && ' ' + notice.endTime}</p>
        : notice.startTime && <p className="text-sm">Shift · {notice.startTime}{notice.endTime && '–' + notice.endTime}</p>}
      {notice.reportingTime && <p className="text-sm">Reporting · {notice.reportingTime}</p>}
      {notice.venue && <p className="text-sm">Venue · {notice.venue}</p>}
      {notice.updated && <span className="mt-2 self-start rounded-full bg-sky-100 px-2 py-1 text-xs text-sky-900">Deadline updated</span>}
      <div className="mt-auto pt-5">
          <a href="#dashboard-source" onClick={event => { event.preventDefault(); onSource(notice) }} className="inline-flex items-center gap-1 text-sm text-sky-800 underline">
            <Link2 aria-hidden="true" size={15} /> View source
          </a>
        {notice.sample && <span className="ml-3 text-xs text-slate-500">Sample</span>}
      </div>
    </article>
  )
}
export function StudentDashboard({ notices }: { notices: DashboardNotice[] }) {
  const [source, setSource] = useState<DashboardNotice | null>(null)
  const [showAll, setShowAll] = useState(false)
  const [completedKeys, setCompletedKeys] = useState<string[]>(readCompletedDates)
  const [completionMessage, setCompletionMessage] = useState('')
  useEffect(() => {
    const sync = (event: StorageEvent) => {
      if (event.key === completedDatesStorageKey || event.key === null) setCompletedKeys(readCompletedDates())
    }
    window.addEventListener('storage', sync)
    const refresh = () => setCompletedKeys(readCompletedDates())
    window.addEventListener('noticelens-completion', refresh)
    return () => { window.removeEventListener('storage', sync); window.removeEventListener('noticelens-completion', refresh) }
  }, [])
  function toggleCompleted(notice: DashboardNotice) {
    const key = completionKey(notice)
    const wasCompleted = completedKeys.includes(key)
    const next = wasCompleted ? completedKeys.filter(k => k !== key) : [...completedKeys, key]
    setCompletedKeys(next)
    const saved = writeCompletedDates(next)
    if (saved) window.dispatchEvent(new Event('noticelens-completion'))
    setCompletionMessage((wasCompleted ? 'Completion removed.' : 'Date marked completed.') +
      (saved ? '' : ' Browser storage is unavailable, so this change may not persist.'))
  }
  const { upcoming, past, isCompleted } = groupDashboardDates(notices, completedKeys)
  const urgent = upcoming.filter(n => !isCompleted(n) && daysUntil(n.date) <= 3).length
  return (
    <section aria-labelledby="dashboard-title">
      <div className="dashboard-hero"><p className="text-xs font-semibold uppercase tracking-widest text-sky-800">Student workspace</p>
      <h2 id="dashboard-title" className="mt-1 text-3xl font-bold text-slate-900">Student dashboard</h2>
      <p className="mt-2 text-sm text-slate-600">Upcoming campus deadlines and exams, ordered by date.</p></div>
      <div className="dashboard-stats my-5 grid grid-cols-3 gap-3">
        <div className="rounded-xl bg-white p-4">Upcoming <strong>{upcoming.length}</strong></div>
        <div className="rounded-xl bg-white p-4">Exams <strong>{upcoming.filter(n => n.kind === 'exam').length}</strong></div>
        <div className="rounded-xl bg-white p-4">Within 3 days <strong>{urgent}</strong></div>
      </div>
      <h3 className="mb-3 text-lg font-semibold">Upcoming dates</h3>
      <p role="status" className={completionMessage ? 'mb-3 text-sm' : 'sr-only'}>{completionMessage}</p>
      {upcoming.length === 0 && <p>No upcoming dates match this dashboard. Check your profile or saved notices.</p>}
      {upcoming.some(isCompleted) && <p className="mb-3 text-sm">{upcoming.filter(isCompleted).length} completed. Select the check button again to undo.</p>}
      <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
        {(showAll ? upcoming : upcoming.slice(0, 12)).map(n => <NoticeCard key={n.id} notice={n} onSource={setSource} completed={isCompleted(n)} onToggle={toggleCompleted} />)}
      </div>
      {upcoming.length > 12 && <button type="button" className={buttonStyles('text', 'mt-4')} onClick={() => setShowAll(!showAll)}>{showAll ? 'Show fewer dates' : 'Show all upcoming dates'}</button>}
      {past.length > 0 && <details className="mt-4"><summary>Past dates</summary>
        {past.map(n => <NoticeCard key={n.id} notice={n} onSource={setSource} completed={isCompleted(n)} onToggle={toggleCompleted} />)}
      </details>}
      {source && <SourceViewer key={source.id} notice={source} onClose={() => setSource(null)} />}
    </section>
  )
}
