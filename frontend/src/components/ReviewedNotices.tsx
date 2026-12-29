import { useEffect, useState } from 'react'
import { NoticeFilters } from './NoticeFilters'
import { NoticeUpload } from './NoticeUpload'
import { NoticeHistory } from './NoticeHistory'

export type ReviewedNotice = {
  id: string
  title: string
  source: string
  text: string
  details: { label: string; value: string }[]
  events: { date: string; kind: string }[]
  unresolvedDates: string[]
}

export async function saveReviewedNotice(notice: ReviewedNotice) {
  const response = await fetch('/api/reviewed-notices', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(notice),
  })
  if (!response.ok) throw new Error('Could not save the reviewed notice.')
  window.dispatchEvent(new Event('reviewed-notice-saved'))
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
    <section id="saved-notices" className="mt-8 space-y-4" aria-label="Saved notices">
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
          {notice.events.map((event, index) => <p key={index}>{event.kind}: {event.date}</p>)}
          {notice.unresolvedDates.map(date => <p key={date}>Flagged date: {date}</p>)}
          <div className="mt-3">
            <button type="button" className="text-indigo-700 underline" onClick={() => setRevising(revising === notice.id ? null : notice.id)}>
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
