import { buttonStyles } from './ui/buttonStyles'
import { useEffect, useState } from 'react'
import type { ReviewedNotice } from './ReviewedNotices'
import { compareNoticeEvents, describeEvent } from '../utils/revisionDates'

type Revision = { number: number; createdAt: string; notice: ReviewedNotice }

export function NoticeHistory({ noticeId }: { noticeId: string }) {
  const [open, setOpen] = useState(false)
  const [history, setHistory] = useState<Revision[]>([])
  const [from, setFrom] = useState(1)
  const [to, setTo] = useState(1)
  const [error, setError] = useState('')
  useEffect(() => {
    if (!open) return
    let active = true
    async function load() {
      try {
        const response = await fetch('/api/reviewed-notices/' + noticeId + '/revisions')
        if (!response.ok) throw new Error()
        const items: Revision[] = await response.json()
        if (!active) return
        setHistory(items)
        setFrom(items[items.length - 1]?.number ?? 1)
        setTo(items[0]?.number ?? 1)
        setError('')
      } catch {
        if (active) setError('Could not load revision history.')
      }
    }
    load()
    window.addEventListener('reviewed-notice-saved', load)
    return () => {
      active = false
      window.removeEventListener('reviewed-notice-saved', load)
    }
  }, [noticeId, open])
  const original = history.find(item => item.number === from)
  const revised = history.find(item => item.number === to)
  const changes = original && revised ? compareNoticeEvents(original.notice.events, revised.notice.events) : []
  return (
    <div className="mt-4 space-y-3 border-t border-slate-200 pt-3">
      <button type="button" className={buttonStyles('text')} aria-expanded={open} onClick={() => setOpen(!open)}>
        {open ? 'Hide history' : 'Revision history'}
      </button>
      {open && <div className="space-y-3">
        {error && <p role="alert">{error}</p>}
        {history.length === 1 && <p>No earlier revision yet.</p>}
        {history.length > 1 && <>
          <div className="grid gap-3 sm:grid-cols-2">
            <label>Original revision
              <select className="block w-full rounded border p-2" value={from} onChange={e => setFrom(Number(e.target.value))}>
                {history.map(item => <option key={item.number} value={item.number}>Revision {item.number} · {item.createdAt}</option>)}
              </select>
            </label>
            <label>Revised version
              <select className="block w-full rounded border p-2" value={to} onChange={e => setTo(Number(e.target.value))}>
                {history.map(item => <option key={item.number} value={item.number}>Revision {item.number} · {item.createdAt}</option>)}
              </select>
            </label>
          </div>
          <h4 className="font-semibold">Event changes</h4>
          <p>{changes.filter(c => c.status === 'unchanged').length} unchanged</p>
          {!changes.some(c => c.status !== 'unchanged') && <p>No event changes between these revisions.</p>}
          <ul className="space-y-1">
            {changes.filter(c => c.status !== 'unchanged').map((change, index) => {
              const event = change.revised ?? change.previous
              return <li key={change.key || 'review-' + index} className="rounded bg-amber-50 p-2 text-amber-950">
                <strong>{change.status} · {event?.subject || 'Unidentified event'}</strong>
                <p>{[event?.branch, event?.semester && 'Semester ' + event.semester, event?.paperCode].filter(Boolean).join(' · ')}</p>
                <p>Previous · {describeEvent(change.previous)}</p><p>Revised · {describeEvent(change.revised)}</p>
                {change.status === 'review' && <p>Identity requires manual review.</p>}
              </li>
            })}
          </ul>
          <div className="grid gap-3 sm:grid-cols-2">
            <div><h4 className="font-semibold">Original text</h4><pre className="extracted-text whitespace-pre-wrap rounded bg-slate-50 p-3">{original?.notice.text}</pre></div>
            <div><h4 className="font-semibold">Revised text</h4><pre className="extracted-text whitespace-pre-wrap rounded bg-slate-50 p-3">{revised?.notice.text}</pre></div>
          </div>
        </>}
      </div>}
    </div>
  )
}
