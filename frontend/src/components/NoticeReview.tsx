import { useRef, useState } from 'react'
import { saveReviewedNotice } from './ReviewedNotices'
type Detail = { label: string; value: string }
type DateItem = { date: string; deadline: boolean }
type Kind = 'date' | 'deadline' | 'exam'
type Props = { text: string; source: string; dates: DateItem[]; academicDetails: Detail[]; noticeId?: string; onSaved?: () => void }
export function NoticeReview({ text, source, dates, academicDetails, noticeId, onSaved }: Props) {
  const id = useRef(noticeId ?? crypto.randomUUID())
  const ambiguous = Array.from(new Set(text.match(/\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b/g) ?? []))
  const [details, setDetails] = useState(() => [...academicDetails, ...['Branch', 'Category'].filter(label => !academicDetails.some(d => d.label.toLowerCase() === label.toLowerCase() || (label === 'Branch' && d.label.toLowerCase() === 'department'))).map(label => ({ label, value: '' }))])
  const [reviewDates, setReviewDates] = useState(dates)
  const [kinds, setKinds] = useState<Kind[]>(dates.map(d => d.deadline ? 'deadline' : 'date'))
  const [resolved, setResolved] = useState<Record<string, string>>({})
  const [message, setMessage] = useState('')
  const [saving, setSaving] = useState(false)
  async function save() {
    setSaving(true)
    setMessage('')
    try {
      const events = reviewDates.map((d, index) => ({ date: d.date, kind: kinds[index] }))
      for (const raw of ambiguous) {
        if (resolved[raw]) events.push({ date: resolved[raw], kind: 'date' })
      }
      const title = details.find(d => d.label.toLowerCase() === 'course')?.value || 'Campus notice'
      await saveReviewedNotice({ id: id.current, title, source, text, details, events, unresolvedDates: ambiguous.filter(raw => !resolved[raw]) })
      setMessage('Review saved to the notices list.')
      onSaved?.()
    } catch {
      setMessage('Could not save the review. Please try again.')
    } finally {
      setSaving(false)
    }
  }
  return (
    <section aria-label="Notice review" className="mt-4 space-y-3 rounded-lg border border-slate-300 p-4 text-sm">
      <h3 className="text-lg font-semibold">Notice review</h3>
      <p>Correct extracted details before saving.</p>
      <h4 className="font-semibold">Academic details</h4>
      {details.map((item, index) => (
        <label key={index} className="block">{item.label}
          <input className="block w-full rounded border p-2" value={item.value}
            onChange={event => { setMessage(''); setDetails(details.map((d, i) => i === index ? { ...d, value: event.target.value } : d)) }} />
        </label>
      ))}
      {details.length === 0 && <p>No academic details detected.</p>}
      <h4 className="font-semibold">Dates and deadlines</h4>
      {reviewDates.map((item, index) => (
        <div key={index} className="flex gap-3">
          <input type="date" aria-label="Correct date" value={item.date}
            onChange={event => { setMessage(''); setReviewDates(reviewDates.map((d, i) => i === index ? { ...d, date: event.target.value } : d)) }} />
          <select aria-label="Date type" value={kinds[index]}
            onChange={event => { setMessage(''); setKinds(kinds.map((k, i) => i === index ? event.target.value as Kind : k)) }}>
            <option value="date">General date</option>
            <option value="deadline">Deadline</option>
            <option value="exam">Exam</option>
          </select>
        </div>
      ))}
      {ambiguous.map(raw => (
        <label key={raw} className="block text-amber-900">Ambiguous date: {raw}. Enter the intended date or leave it flagged.
          <input type="date" className="block rounded border p-2" value={resolved[raw] ?? ''}
            onChange={event => { setMessage(''); setResolved({ ...resolved, [raw]: event.target.value }) }} />
        </label>
      ))}
      <button type="button" disabled={saving || reviewDates.some(d => !d.date)}
        className="rounded bg-slate-900 px-3 py-2 text-white disabled:opacity-50" onClick={save}>
        {saving ? 'Saving...' : 'Save reviewed notice'}
      </button>
      {message && <p role="status">{message}</p>}
    </section>
  )
}
