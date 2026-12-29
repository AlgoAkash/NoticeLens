import { useRef, useState } from 'react'
import { saveReviewedNotice, type NoticeEvent } from './ReviewedNotices'
type Detail = { label: string; value: string }
type DateItem = { date: string; deadline: boolean }
type Props = { text: string; source: string; dates: DateItem[]; academicEvents?: NoticeEvent[]; academicDetails: Detail[]; noticeId?: string; onSaved?: () => void }

export function NoticeReview({ text, source, dates, academicEvents = [], academicDetails, noticeId, onSaved }: Props) {
  const id = useRef(noticeId ?? crypto.randomUUID())
  const ambiguous = Array.from(new Set(text.match(/\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b/g) ?? []))
  const [details, setDetails] = useState(() => [...academicDetails, ...['Branch', 'Semester', 'Category'].filter(label => !academicDetails.some(d => d.label.toLowerCase() === label.toLowerCase() || (label === 'Branch' && d.label.toLowerCase() === 'department'))).map(label => ({ label, value: '' }))])
  const [events, setEvents] = useState<NoticeEvent[]>(() => [
    ...academicEvents,
    ...dates.filter(d => !academicEvents.some(e => e.date === d.date)).map(d => ({ date: d.date, kind: d.deadline ? 'deadline' : 'date' })),
  ].sort((a, b) => a.date.localeCompare(b.date)))
  const [limit, setLimit] = useState(20)
  const [resolved, setResolved] = useState<Record<string, string>>({})
  const [message, setMessage] = useState('')
  const [saving, setSaving] = useState(false)
  const update = (index: number, field: keyof NoticeEvent, value: string) => {
    setMessage('')
    setEvents(old => old.map((event, i) => i === index ? { ...event, [field]: value } : event))
  }

  async function save() {
    setSaving(true)
    setMessage('')
    try {
      const savedEvents = [...events]
      for (const raw of ambiguous) {
        if (resolved[raw]) savedEvents.push({ date: resolved[raw], kind: 'date' })
      }
      const title = details.find(d => d.label.toLowerCase() === 'course')?.value || 'Campus notice'
      await saveReviewedNotice({ id: id.current, title, source, text, details, events: savedEvents, unresolvedDates: ambiguous.filter(raw => !resolved[raw]) })
      setMessage('Review saved to the notices list.')
      onSaved?.()
    } catch {
      setMessage('Could not save the review. Please try again.')
    } finally {
      setSaving(false)
    }
  }
  return (
    <section id={noticeId ? 'revision-review-' + noticeId : 'notice-review'} aria-label="Notice review" className="mt-4 space-y-3 rounded-lg border border-slate-300 p-4 text-sm">
      <h3 className="text-lg font-semibold">Notice review</h3>
      <p>Correct extracted details and subject dates before saving.</p>
      <button type="button" disabled={saving || events.some(d => !d.date)} className="rounded bg-slate-900 px-3 py-2 text-white disabled:opacity-50" onClick={save}>
        {saving ? 'Saving...' : 'Save reviewed notice'}
      </button>
      {message && <p role="status">{message} <a className="text-indigo-700 underline" href="#saved-notices">View saved notices</a></p>}
      <h4 className="font-semibold">Academic details</h4>
      {details.map((item, index) => (
        <label key={index} className="block">{item.label}
          <input className="block w-full rounded border p-2" value={item.value}
            onChange={event => { setMessage(''); setDetails(details.map((d, i) => i === index ? { ...d, value: event.target.value } : d)) }} />
        </label>
      ))}
      <h4 className="font-semibold">Subjects, dates and deadlines ({events.length})</h4>
      {events.length === 0 && <p>No dates detected.</p>}
      {events.slice(0, limit).map((item, index) => (
        <fieldset key={index} className="grid gap-2 rounded border p-3 sm:grid-cols-2">
          <legend className="px-1">Date {index + 1}</legend>
          <label>Subject<input className="block w-full rounded border p-2" value={item.subject ?? ''} onChange={e => update(index, 'subject', e.target.value)} /></label>
          <label>Date<input className="block w-full rounded border p-2" type="date" value={item.date} onChange={e => update(index, 'date', e.target.value)} /></label>
          <label>Date type<select className="block w-full rounded border p-2" value={item.kind} onChange={e => update(index, 'kind', e.target.value)}>
            <option value="date">General date</option><option value="deadline">Deadline</option><option value="exam">Exam</option>
          </select></label>
          <label>Category<input className="block w-full rounded border p-2" placeholder="e.g. Exam form" value={item.category ?? ''} onChange={e => update(index, 'category', e.target.value)} /></label>
          <label>Branch<input className="block w-full rounded border p-2" value={item.branch ?? ''} onChange={e => update(index, 'branch', e.target.value)} /></label>
          <label>Semester<input className="block w-full rounded border p-2" value={item.semester ?? ''} onChange={e => update(index, 'semester', e.target.value)} /></label>
          {item.paperCode && <span>Paper code · {item.paperCode}</span>}
        </fieldset>
      ))}
      {limit < events.length && <button type="button" className="text-indigo-700 underline" onClick={() => setLimit(n => n + 20)}>Show more dates</button>}
      {ambiguous.map(raw => (
        <label key={raw} className="block">Ambiguous date: {raw}. Enter the intended date or leave it flagged.
          <input type="date" className="block rounded border p-2" value={resolved[raw] ?? ''}
            onChange={event => { setMessage(''); setResolved({ ...resolved, [raw]: event.target.value }) }} />
        </label>
      ))}
      <button type="button" disabled={saving || events.some(d => !d.date)}
        className="rounded bg-slate-900 px-3 py-2 text-white disabled:opacity-50" onClick={save}>
        {saving ? 'Saving...' : 'Save reviewed notice'}
      </button>
      {message && <p role="status">{message}</p>}
    </section>
  )
}
