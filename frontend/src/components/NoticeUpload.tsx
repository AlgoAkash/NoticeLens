import { useState, type FormEvent } from 'react'
import { NoticeReview } from './NoticeReview'
import type { NoticeEvent } from './ReviewedNotices'

type DetectedDate = { date: string; deadline: boolean }
type AcademicDetail = { label: string; value: string }
type PdfDetails = { text?: string; dates?: DetectedDate[]; academicDetails?: AcademicDetail[]; academicEvents?: NoticeEvent[]; source?: string }
type Feedback = PdfDetails & {
  error: boolean
  message: string
}

const maxPdfBytes = 10 * 1024 * 1024
const fieldStyle = 'mt-1 block w-full rounded-md border border-slate-300 px-3 py-2'

export function NoticeUpload({ revisionId, onSaved }: { revisionId?: string; onSaved?: () => void }) {
  const [feedback, setFeedback] = useState<Feedback | null>(null)
  const [checking, setChecking] = useState(false)

  async function reviewNotice(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const file = data.get('pdf')
    const hasFile = file instanceof File && file.name !== ''
    const text = String(data.get('noticeText') ?? '').trim()
    const source = String(data.get('source') ?? '').trim()
    const published = String(data.get('published') ?? '')
    const reject = (message: string) => setFeedback({ error: true, message })

    if (!source) return reject('Enter the notice source.')
    if (hasFile === Boolean(text)) return reject('Choose one PDF or paste notice text.')
    let extractedText = ''
    let detectedDates: DetectedDate[] | undefined
    let academicDetails: AcademicDetail[] | undefined
    let academicEvents: NoticeEvent[] | undefined
    if (hasFile) {
      if (!/\.pdf$/i.test(file.name) || (file.type && file.type !== 'application/pdf')) {
        return reject('Choose a PDF file.')
      }
      if (file.size === 0 || file.size > maxPdfBytes) return reject('Choose a nonempty PDF up to 10 MB.')
      setChecking(true)
      setFeedback(null)
      try {
        if (await file.slice(0, 5).text() !== '%PDF-') return reject('This file has an invalid PDF header.')
        const response = await fetch('/api/notices/extract-pdf', { method: 'POST', body: data })
        const result: PdfDetails & { message?: string } = await response.json()
        if (!response.ok || !result.text) return reject(result.message ?? 'Could not extract PDF text.')
        extractedText = result.text
        detectedDates = result.dates ?? []
        academicDetails = result.academicDetails ?? []
        academicEvents = result.academicEvents ?? []
      } catch {
        return reject('Could not review the PDF. Check the connection and try again.')
      } finally {
        setChecking(false)
      }
    }

    if (!hasFile) {
      setChecking(true)
      try {
        const response = await fetch('/api/notices/extract-text', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ text }),
        })
        const result: PdfDetails & { message?: string } = await response.json()
        if (!response.ok || !result.text) return reject(result.message ?? 'Could not review the notice text.')
        extractedText = result.text
        detectedDates = result.dates ?? []
        academicDetails = result.academicDetails ?? []
        academicEvents = result.academicEvents ?? []
      } catch {
        return reject('Could not review the text. Check the connection and try again.')
      } finally {
        setChecking(false)
      }
    }

    const input = hasFile ? file.name : 'Pasted notice text'
    const date = published ? ' · Published ' + published : ''
    setFeedback({ error: false, message: input + ' · Source: ' + source + date, text: extractedText, dates: detectedDates, academicDetails, academicEvents, source })
  }

  return (
    <section aria-labelledby={revisionId ? 'revision-upload-title' : 'notice-upload-title'} className="workspace-panel mt-8 rounded-lg border border-slate-200 bg-white p-5">
      <h2 id={revisionId ? 'revision-upload-title' : 'notice-upload-title'} className="text-lg font-semibold text-slate-900">Notice Upload</h2>
      <p className="mt-1 text-sm text-slate-600">Extract text from one PDF or review pasted notice text.</p>
      <form className="mt-4" onSubmit={reviewNotice} onChange={() => setFeedback(null)}>
        <fieldset disabled={checking} className="min-w-0 space-y-4">
          <label className="block text-sm">
            PDF file (up to 10 MB)
            <input name="pdf" type="file" accept=".pdf,application/pdf" className={fieldStyle} />
          </label>
          <label className="block text-sm">
            Notice text
            <textarea name="noticeText" rows={4} maxLength={20000} className={fieldStyle} />
          </label>
          <label className="block text-sm">
            Source (department, office, or URL)
            <input name="source" required maxLength={300} className={fieldStyle} />
          </label>
          <label className="block text-sm">
            Publication date (optional)
            <input name="published" type="date" className={fieldStyle} />
          </label>
          <button type="submit" className="rounded-md bg-slate-900 px-4 py-2 text-sm font-medium text-white disabled:opacity-60">
            {checking ? 'Checking PDF…' : 'Review notice'}
          </button>
        </fieldset>
        {feedback && (
          <p role={feedback.error ? 'alert' : 'status'} className="mt-4 break-words text-sm text-slate-700">
            {feedback.message}
          </p>
        )}
        {feedback?.text && (
          <div className="mt-3 flex flex-wrap items-center gap-3">
            <a className="text-indigo-700 underline" href={revisionId ? '#revision-review-' + revisionId : '#notice-review'}>Jump to review and save</a>
            <details className="w-full">
              <summary className="cursor-pointer font-medium">Show extracted notice text</summary>
              <pre aria-label="Extracted notice text" className="extracted-text mt-3 whitespace-pre-wrap break-words text-sm">{feedback.text}</pre>
            </details>
          </div>
        )}
      </form>
      {feedback?.text && feedback.dates && feedback.academicDetails && (
        <NoticeReview academicEvents={feedback.academicEvents ?? []} noticeId={revisionId} onSaved={onSaved} text={feedback.text} source={feedback.source ?? ''} dates={feedback.dates} academicDetails={feedback.academicDetails} />
      )}
    </section>
  )
}
