import { buttonStyles } from './ui/buttonStyles'
import { useRef, useState } from 'react'
import { saveReviewedNotice, type NoticeEvent } from './ReviewedNotices'
import { SourceViewer } from './SourceViewer'
import { sourcePdfUrl } from '../utils/sourcePreview'
import type { DashboardNotice } from '../types/dashboard'

type Detail = { label: string; value: string }
type Props = { text: string; source: string; academicEvents: NoticeEvent[]; academicDetails: Detail[];
  series?: string; sourcePdfId?: string; ocrPages?: number[]; issues: string[]; noticeId?: string; onSaved?: () => void; onSavingChange?: (saving: boolean) => void; onReset?: () => void }

const fields: { key: keyof NoticeEvent; label: string; type?: string }[] = [
  { key: 'subject', label: 'Subject' }, { key: 'paperCode', label: 'Paper code' },
  { key: 'branch', label: 'Branch' }, { key: 'semester', label: 'Semester' },
  { key: 'startDate', label: 'Range start date', type: 'date' },
  { key: 'date', label: 'Date', type: 'date' }, { key: 'examType', label: 'Exam type' },
  { key: 'startTime', label: 'Start time', type: 'time' }, { key: 'endTime', label: 'End time', type: 'time' },
  { key: 'reportingTime', label: 'Reporting time', type: 'time' }, { key: 'venue', label: 'Venue' },
  { key: 'category', label: 'Category' },
  { key: 'eligibility', label: 'Eligibility' },
  { key: 'registrationStatus', label: 'Registration status' },
]

export function NoticeReview({ text, source, sourcePdfId, ocrPages = [], academicEvents, academicDetails, series = '', issues, noticeId, onSaved, onSavingChange, onReset }: Props) {
  const id = useRef(noticeId ?? crypto.randomUUID())
  const [scope, setScope] = useState(series)
  const [details, setDetails] = useState(academicDetails)
  const [events, setEvents] = useState<NoticeEvent[]>(academicEvents)
  const [unresolved, setUnresolved] = useState(issues)
  const [limit, setLimit] = useState(20)
  const [message, setMessage] = useState('')
  const [saving, setSaving] = useState(false)
  const [ocrChecked, setOcrChecked] = useState(false)
  const [preview, setPreview] = useState<DashboardNotice | null>(null)
  const originalPdf = sourcePdfUrl(sourcePdfId, ocrPages[0]?.toString())
  const update = (index: number, field: keyof NoticeEvent, value: string) => {
    setMessage('')
    setEvents(old => old.map((event, i) => i === index ? { ...event, [field]: value } : event))
  }
  async function save() {
    setSaving(true)
    onSavingChange?.(true)
    setMessage('')
    try {
      const title = details.find(d => d.label.toLowerCase() === 'course')?.value || 'Campus notice'
      await saveReviewedNotice({ id: id.current, title, source, sourcePdfId, ocrPages, text, details, events, series: scope,
        unresolvedDates: [...unresolved, ...events.filter(e => e.reviewIssue).map(e => e.reviewIssue + ' · ' + (e.subject || 'Event'))] })
      setMessage('Review saved to the notices list.')
      onSaved?.()
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Could not save the review.')
    } finally { setSaving(false); onSavingChange?.(false) }
  }
  return (
    <section id={noticeId ? 'revision-review-' + noticeId : 'notice-review'} aria-label="Notice review" className="mt-4 space-y-3 rounded-lg border border-slate-300 p-4 text-sm">
      <h3 className="text-lg font-semibold">Notice review</h3>
      <p>Correct each event and confirm flagged records before they appear on the dashboard.</p>
      <section className="rounded-lg border border-slate-300 p-3" aria-label="Extraction quality summary">
        <h4 className="font-semibold">Extraction quality summary</h4>
        <p>{events.length} events detected · {events.filter(e => e.reviewIssue).length} flagged for review</p>
        <p>{events.filter(e => !e.date).length} missing dates · {events.filter(e => !e.subject?.trim()).length} missing titles</p>
        <p>Exams without a paper code or academic scope · {events.filter(e => e.kind === 'exam' && (!e.paperCode || !e.branch || !e.semester)).length}</p>
        {events.some(e => e.reviewIssue) && <details><summary className="cursor-pointer">Review flagged events</summary>
          <ul>{events.filter(e => e.reviewIssue).map((e, i) => <li key={i}>{e.subject || 'Untitled event'} · {e.reviewIssue}</li>)}</ul>
        </details>}
      </section>
      {ocrPages.length > 0 && <div className="rounded-lg bg-amber-100 p-3 text-amber-950">
        <p>OCR was used on {ocrPages.length} page(s). Check subjects, dates and times against the original PDF.</p>
        <label><input type="checkbox" checked={ocrChecked} onChange={e => setOcrChecked(e.target.checked)} /> I reviewed the OCR results</label>
      </div>}
      {originalPdf && <a href={originalPdf} target="_blank" rel="noreferrer" className="text-indigo-700 underline">Open original PDF</a>}
      <button type="button" disabled={saving || (ocrPages.length > 0 && !ocrChecked)} className={buttonStyles('primary')} onClick={save}>
        {saving ? 'Saving...' : 'Save reviewed notice'}
      </button>
      {onReset && <button type="button" disabled={saving} className={buttonStyles('secondary', 'ml-2')} onClick={onReset}>
        Reset analysis workspace
      </button>}
      {message && <p role="status">{message} <a className="text-indigo-700 underline" href="#saved-notices">View saved notices</a></p>}
      <h4 className="font-semibold">Academic details</h4>
      <label className="block">Notice series or session<input className="block w-full rounded border p-2" value={scope} onChange={e => setScope(e.target.value)} /></label>
      {details.map((item, index) => (
        <label key={index} className="block">{item.label}
          <input className="block w-full rounded border p-2" value={item.value}
            onChange={e => setDetails(old => old.map((d, i) => i === index ? { ...d, value: e.target.value } : d))} />
        </label>
      ))}
      {unresolved.map((issue, index) => <p key={index} className="text-amber-800">Flagged · {issue}{' '}
        <button type="button" className={buttonStyles('text')} onClick={() => setUnresolved(old => old.filter((_, i) => i !== index))}>Mark checked</button></p>)}
      <h4 className="font-semibold">Subjects, dates and deadlines ({events.length})</h4>
      <p className="text-slate-600">Expand a record to correct its details before saving.</p>
      {events.length === 0 && <p>No structured events detected. Add a reviewed event if needed.</p>}
      {events.slice(0, limit).map((item, index) => (
        <details key={item.eventKey || 'new-' + index} open={index === 0}
          className="review-record rounded-xl border border-slate-300">
          <summary className="cursor-pointer p-3">
            <span className="font-semibold">{item.subject || 'Event'}</span>
            <span className="ml-2 text-xs text-slate-600">{' · '}{[item.paperCode, item.branch, item.semester && 'Sem ' + item.semester, item.date || 'Date needs review', item.startTime && item.startTime + (item.endTime ? '–' + item.endTime : '')].filter(Boolean).join(' · ')}</span>
            {item.reviewIssue && <span className="ml-2 rounded-full bg-amber-100 px-2 py-1 text-xs text-amber-900">Needs review</span>}
          </summary>
        <fieldset className="grid gap-3 border-t border-slate-300 p-3 sm:grid-cols-2">
          <legend className="sr-only">Edit {item.subject || 'event'} {index + 1}</legend>
          {fields.map(({ key, label, type }) => <label key={key}>{label}
            <input className="block w-full rounded border p-2" type={type ?? 'text'} value={item[key] ?? ''}
              onChange={e => update(index, key, e.target.value)} />
          </label>)}
          <label>Event type<select className="block w-full rounded border p-2" value={item.kind} onChange={e => update(index, 'kind', e.target.value)}>
            <option value="date">General date</option><option value="deadline">Deadline</option><option value="exam">Exam</option>
          </select></label>
          {item.kind === 'exam' && <label><input type="checkbox" checked={item.identityConfirmed === 'true'}
            onChange={e => update(index, 'identityConfirmed', e.target.checked ? 'true' : '')} /> Confirm identity change if replacing an existing exam</label>}
          {item.sourcePage && <p>Source page {item.sourcePage}</p>}
          {sourcePdfId && <button type="button" className={buttonStyles('text')} onClick={() => setPreview({
            id: 'review-' + index, title: item.subject || 'Notice source', date: item.date,
            kind: item.kind === 'exam' ? 'exam' : item.kind === 'date' ? 'date' : 'deadline', source, text, sourcePdfId,
            sourcePage: item.sourcePage, evidence: item.evidence, ocr: ocrPages.includes(Number(item.sourcePage)),
          })}>Preview source page</button>}
          {item.evidence && <details><summary>Source evidence</summary><pre className="whitespace-pre-wrap">{item.evidence}</pre></details>}
          {item.reviewIssue && <p className="text-amber-800">{item.reviewIssue}{' '}
            <button type="button" className={buttonStyles('text')} disabled={!item.date || !item.subject} onClick={() => update(index, 'reviewIssue', '')}>Confirm correction</button></p>}
        </fieldset>
        </details>
      ))}
      {limit < events.length && <button type="button" className={buttonStyles('text')} onClick={() => setLimit(n => n + 20)}>Show more dates</button>}
      <button type="button" className={buttonStyles('text')} onClick={() => setEvents(old => [...old, { date: '', kind: 'deadline', reviewIssue: 'Manually added event' }])}>Add event</button>
      <button type="button" disabled={saving || (ocrPages.length > 0 && !ocrChecked)} className={buttonStyles('primary')} onClick={save}>Save reviewed notice</button>
      {onReset && <button type="button" disabled={saving} className={buttonStyles('secondary', 'ml-2')} onClick={onReset}>
        Reset analysis workspace
      </button>}
      {preview && <SourceViewer key={preview.id} notice={preview} onClose={() => setPreview(null)} />}
    </section>
  )
}
