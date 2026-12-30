import { buttonStyles } from './ui/buttonStyles'
import { useEffect, useState } from 'react'
import { NoticeFilters } from './NoticeFilters'
import { NoticeUpload } from './NoticeUpload'
import { NoticeHistory } from './NoticeHistory'

import type { NoticeEvent, ReviewedNotice } from '../types/notice'
export type { NoticeEvent, ReviewedNotice } from '../types/notice'

export async function saveReviewedNotice(notice: ReviewedNotice) {
  const response = await fetch('/api/reviewed-notices', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(notice),
  })
  if (!response.ok) {
    const error = await response.json().catch(() => ({}))
    throw new Error(error.detail || error.message || 'Could not save the reviewed notice.')
  }
  window.dispatchEvent(new Event('reviewed-notice-saved'))
}

function NoticeEventList({ notice }: { notice: ReviewedNotice }) {
  const [showAll, setShowAll] = useState(false)
  return <>
    <ul className="my-3 space-y-1">
      {(showAll ? notice.events : notice.events.slice(0, 6)).map((event, index) => <li key={notice.id + ':' + (event.eventKey ?? 'legacy-' + index)} className="rounded bg-slate-50 p-2">
        <strong>{event.subject || notice.title}</strong> · {event.kind} · <time dateTime={event.date}>{event.date}</time>
        {event.paperCode && <> · {event.paperCode}</>}
        {event.branch && <> · {event.branch}</>}
        {event.semester && <> · Semester {event.semester}</>}
        {event.eligibility && <> · Eligibility: {event.eligibility}</>}
        {event.category && <> · {event.category}</>}
        {event.examType && <> · {event.examType}</>}
        {event.startTime && <> · {event.startTime}{event.endTime && '–' + event.endTime}</>}
        {event.reportingTime && <> · Reporting {event.reportingTime}</>}
        {event.venue && <> · {event.venue}</>}
        {event.sourcePage && <> · Page {event.sourcePage}</>}
        {event.reviewIssue && <p className="text-amber-800">Needs review · {event.reviewIssue}</p>}
      </li>)}
    </ul>
    {notice.events.length > 6 && <button type="button" className={buttonStyles('text')} onClick={() => setShowAll(!showAll)}>
      {showAll ? 'Show fewer dates' : `Show all ${notice.events.length} dates`}
    </button>}
  </>
}

export function ReviewedNotices() {
  const [notices, setNotices] = useState<ReviewedNotice[]>([])
  const [error, setError] = useState('')
  const [revising, setRevising] = useState<string | null>(null)
  useEffect(() => {
    async function load() {
      try {
        const response = await fetch('/api/reviewed-notices')
        if (!response.ok) throw new Error()
        setNotices(await response.json())
        setError('')
      } catch {
        setError('Could not load saved notices.')
      }
    }
    load()
    window.addEventListener('reviewed-notice-saved', load)
    return () => window.removeEventListener('reviewed-notice-saved', load)
  }, [])
  return (
    <NoticeFilters notices={notices}>{visible => (
    <section id="saved-notices" className="saved-notices mt-8 space-y-4" aria-label="Saved notices">
      <h2 className="text-xl font-semibold">Saved notices</h2>
      {error && <p role="alert">{error}</p>}
      {!error && visible.length === 0 && <p>No matching notices.</p>}
      {visible.map(notice => (
        <article key={notice.id} className="rounded-lg border border-slate-200 bg-white p-5">
          <h3 className="font-semibold">{notice.title}</h3>
          <p className="text-sm">Source: {notice.source}</p>
          {(notice.source.startsWith('https://') || notice.source.startsWith('http://')) && (
            <a href={notice.source} target="_blank" rel="noreferrer" className="text-sky-800 underline">View source</a>
          )}
          {notice.details.map((detail, index) => <p key={index}>{detail.label}: {detail.value}</p>)}
          <NoticeEventList notice={notice} />
          {notice.unresolvedDates.map(date => <p key={date}>Flagged date: {date}</p>)}
          <div className="mt-3">
            <button type="button" className={buttonStyles('text')} onClick={() => setRevising(revising === notice.id ? null : notice.id)}>
              {revising === notice.id ? 'Cancel revision' : 'Revise notice'}
            </button>
          </div>
          <NoticeHistory noticeId={notice.id} />
          {revising === notice.id && <NoticeUpload revisionId={notice.id} onSaved={() => setRevising(null)} />}
        </article>
      ))}
    </section>
    )}</NoticeFilters>
  )
}
