import { buttonStyles } from './ui/buttonStyles'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { NoticeReview } from './NoticeReview'
import { MultiStepLoader } from './ui/multi-step-loader'
import type { NoticeEvent } from './ReviewedNotices'

type DetectedDate = { date: string; deadline: boolean }
type AcademicDetail = { label: string; value: string }
type PdfDetails = { text?: string; dates?: DetectedDate[]; academicDetails?: AcademicDetail[]; academicEvents?: NoticeEvent[]; series?: string; issues?: string[]; source?: string; sourcePdfId?: string; ocrPages?: number[] }
type Feedback = PdfDetails & {
  error: boolean
  message: string
}

const maxPdfBytes = 10 * 1024 * 1024
const fieldStyle = 'mt-1 block w-full rounded-md border border-slate-300 px-3 py-2'
const analysisSteps = [
  { text: 'Validate notice input' },
  { text: 'Extract text and academic details' },
  { text: 'Prepare the review workspace' },
]

export function NoticeUpload({ revisionId, onSaved }: { revisionId?: string; onSaved?: () => void }) {
  const [feedback, setFeedback] = useState<Feedback | null>(null)
  const [checking, setChecking] = useState(false)
  const [activeStep, setActiveStep] = useState(0)
  const [saving, setSaving] = useState(false)
  const [workspaceVersion, setWorkspaceVersion] = useState(0)
  const [resetNotice, setResetNotice] = useState(false)
  const formRef = useRef<HTMLFormElement>(null)
  const request = useRef<AbortController | null>(null)
  useEffect(() => () => request.current?.abort(), [])
  useEffect(() => {
    if (workspaceVersion > 0) {
      formRef.current?.querySelector<HTMLTextAreaElement>('textarea[name="noticeText"]')?.focus()
    }
  }, [workspaceVersion])

  function resetWorkspace() {
    request.current?.abort()
    request.current = null
    setWorkspaceVersion(version => version + 1)
    setFeedback(null)
    setChecking(false)
    setActiveStep(0)
    setResetNotice(true)
  }

  function cancelAnalysis() {
    request.current?.abort()
    request.current = null
    setChecking(false)
    setFeedback({ error: false, message: 'Analysis canceled. Your input is still available.' })
  }

  async function reviewNotice(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setResetNotice(false)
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
    let series = ''
    let sourcePdfId: string | undefined
    let ocrPages: number[] | undefined
    let issues: string[] = []
    const controller = new AbortController()
    request.current?.abort()
    request.current = controller
    if (hasFile) {
      if (!/\.pdf$/i.test(file.name) || (file.type && file.type !== 'application/pdf')) {
        return reject('Choose a PDF file.')
      }
      if (file.size === 0 || file.size > maxPdfBytes) return reject('Choose a nonempty PDF up to 10 MB.')
      setActiveStep(0)
      setChecking(true)
      setFeedback(null)
      try {
        const header = await file.slice(0, 5).text()
        if (controller.signal.aborted) return
        if (header !== '%PDF-') return reject('This file has an invalid PDF header.')
        setActiveStep(1)
        const response = await fetch('/api/notices/extract-pdf', { method: 'POST', body: data, signal: controller.signal })
        const result: PdfDetails & { message?: string } = await response.json()
        if (controller.signal.aborted) return
        if (!response.ok || !result.text) return reject(result.message ?? 'Could not extract PDF text.')
        setActiveStep(2)
        extractedText = result.text
        detectedDates = result.dates ?? []
        academicDetails = result.academicDetails ?? []
        academicEvents = result.academicEvents ?? []
        series = result.series ?? ''
        sourcePdfId = result.sourcePdfId
        ocrPages = result.ocrPages
        issues = result.issues ?? []
      } catch {
        if (controller.signal.aborted) return
        return reject('Could not review the PDF. Check the connection and try again.')
      } finally {
        if (!controller.signal.aborted) setChecking(false)
      }
    }

    if (!hasFile) {
      setActiveStep(1)
      setChecking(true)
      try {
        const response = await fetch('/api/notices/extract-text', {
          method: 'POST',
          signal: controller.signal,
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ text }),
        })
        const result: PdfDetails & { message?: string } = await response.json()
        if (controller.signal.aborted) return
        if (!response.ok || !result.text) return reject(result.message ?? 'Could not review the notice text.')
        setActiveStep(2)
        extractedText = result.text
        detectedDates = result.dates ?? []
        academicDetails = result.academicDetails ?? []
        academicEvents = result.academicEvents ?? []
        series = result.series ?? ''
        issues = result.issues ?? []
      } catch {
        if (controller.signal.aborted) return
        return reject('Could not review the text. Check the connection and try again.')
      } finally {
        if (!controller.signal.aborted) setChecking(false)
      }
    }

    const input = hasFile ? file.name : 'Pasted notice text'
    const date = published ? ' · Published ' + published : ''
    setFeedback({ error: false, message: input + ' · Source: ' + source + date, text: extractedText, dates: detectedDates, academicDetails, academicEvents, series, issues, source, sourcePdfId, ocrPages })
  }

  return (
    <section aria-labelledby={revisionId ? 'revision-upload-title' : 'notice-upload-title'} className="workspace-panel mt-8 rounded-lg border border-slate-200 bg-white p-5">
      <MultiStepLoader loadingStates={analysisSteps} loading={checking} activeStep={activeStep} onCancel={cancelAnalysis} />
      <h2 id={revisionId ? 'revision-upload-title' : 'notice-upload-title'} className="text-lg font-semibold text-slate-900">Notice Upload</h2>
      <p className="mt-1 text-sm text-slate-600">Extract text from one PDF or review pasted notice text.</p>
      <form key={workspaceVersion} ref={formRef} className="mt-4" onSubmit={reviewNotice}
        onChange={() => { setFeedback(null); setResetNotice(false) }}>
        <fieldset disabled={checking || saving} className="min-w-0 space-y-4">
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
          <button type="submit" className={buttonStyles('primary')}>
            {checking ? 'Analyzing…' : 'Review notice'}
          </button>
        </fieldset>
        <button type="button" disabled={saving} onClick={resetWorkspace}
          className={buttonStyles('secondary', 'mt-3')}>
          Reset analysis workspace
        </button>
        <p className="mt-1 text-xs text-slate-600">Clears the current input and unsaved review. Saved notices remain unchanged.</p>
        {resetNotice && <p role="status" className="mt-2 text-sm text-slate-600">Workspace reset. Ready for a new notice.</p>}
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
        <NoticeReview sourcePdfId={feedback.sourcePdfId} ocrPages={feedback.ocrPages} series={feedback.series} issues={feedback.issues ?? []} academicEvents={feedback.academicEvents ?? []} noticeId={revisionId} onSaved={onSaved} onSavingChange={setSaving} onReset={resetWorkspace} text={feedback.text} source={feedback.source ?? ''} academicDetails={feedback.academicDetails} />
      )}
    </section>
  )
}
