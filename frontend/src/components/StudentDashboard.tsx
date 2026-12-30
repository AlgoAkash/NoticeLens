import { buttonStyles } from './ui/buttonStyles'
import { useState } from 'react'
import { CalendarDays, ClipboardList, ExternalLink, GraduationCap, Link2 } from 'lucide-react'
import type { DashboardNotice } from '../types/dashboard'
import { daysUntil, formatNoticeDate, sourceUrl, urgencyFor } from '../utils/dashboardDates'
function NoticeCard({ notice, onSource }: { notice: DashboardNotice; onSource: (notice: DashboardNotice) => void }) {
  const days = daysUntil(notice.date)
  const urgency = urgencyFor(days)
  const url = sourceUrl(notice.source)
  const Icon = notice.kind === 'exam' ? GraduationCap : ClipboardList
  const timing = days < 0 ? 'Past date' : days === 0 ? 'Today' : 'In ' + days + (days === 1 ? ' day' : ' days')
  return (
    <article className="notice-card flex flex-col rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="inline-flex items-center gap-2 text-sm font-medium text-slate-600">
          <Icon aria-hidden="true" size={17} />{notice.kind === 'exam' ? 'Exam' : 'Deadline'}
        </span>
        <span className={'rounded-full px-2.5 py-1 text-xs font-semibold ' + urgency.style}>{urgency.label}</span>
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
      {notice.startTime && <p className="text-sm">Shift · {notice.startTime}{notice.endTime && '–' + notice.endTime}</p>}
      {notice.reportingTime && <p className="text-sm">Reporting · {notice.reportingTime}</p>}
      {notice.venue && <p className="text-sm">Venue · {notice.venue}</p>}
      {notice.updated && <span className="mt-2 self-start rounded-full bg-sky-100 px-2 py-1 text-xs text-sky-900">Deadline updated</span>}
      <div className="mt-auto pt-5">
        {url ? (
          <a href={url} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 text-sm text-sky-800 underline">
            <ExternalLink aria-hidden="true" size={15} /> View source
          </a>
        ) : (
          <a href="#dashboard-source" onClick={() => onSource(notice)} className="inline-flex items-center gap-1 text-sm text-sky-800 underline">
            <Link2 aria-hidden="true" size={15} /> View source
          </a>
        )}
        {notice.sample && <span className="ml-3 text-xs text-slate-500">Sample</span>}
      </div>
    </article>
  )
}
export function StudentDashboard({ notices }: { notices: DashboardNotice[] }) {
  const [source, setSource] = useState<DashboardNotice | null>(null)
  const [showAll, setShowAll] = useState(false)
  const sorted = [...notices].sort((a, b) => a.date.localeCompare(b.date))
  const upcoming = sorted.filter(n => daysUntil(n.date) >= 0)
  const past = sorted.filter(n => daysUntil(n.date) < 0)
  const urgent = upcoming.filter(n => daysUntil(n.date) <= 3).length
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
      {upcoming.length === 0 && <p>No upcoming dates yet.</p>}
      <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
        {(showAll ? upcoming : upcoming.slice(0, 12)).map(n => <NoticeCard key={n.id} notice={n} onSource={setSource} />)}
      </div>
      {upcoming.length > 12 && <button type="button" className={buttonStyles('text', 'mt-4')} onClick={() => setShowAll(!showAll)}>{showAll ? 'Show fewer dates' : 'Show all upcoming dates'}</button>}
      {past.length > 0 && <details className="mt-4"><summary>Past dates</summary>
        {past.map(n => <NoticeCard key={n.id} notice={n} onSource={setSource} />)}
      </details>}
      <section id="dashboard-source" className={source ? 'mt-4 rounded-xl bg-white p-5' : 'hidden'}>
        {source && <><h3>Source · {source.source}</h3><p className="whitespace-pre-wrap">{source.text}</p>
          <button className={buttonStyles('secondary')} type="button" onClick={() => setSource(null)}>Close</button></>}
      </section>
    </section>
  )
}
