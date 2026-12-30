import { useEffect, useRef, useState } from 'react'
import { ExternalLink, X } from 'lucide-react'
import type { DashboardNotice } from '../types/dashboard'
import { sourceExcerpt, sourcePageNumber, sourcePdfUrl } from '../utils/sourcePreview'
import { sourceUrl } from '../utils/dashboardDates'
import { buttonStyles } from './ui/buttonStyles'

export function SourceViewer({ notice, onClose }: { notice: DashboardNotice; onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [showPdf, setShowPdf] = useState(false)
  const [pdfId, setPdfId] = useState(notice.sourcePdfId)
  const [attachMessage, setAttachMessage] = useState('')
  const [attaching, setAttaching] = useState(false)
  const page = sourcePageNumber(notice.sourcePage)
  const pdf = sourcePdfUrl(pdfId, notice.sourcePage)
  const external = sourceUrl(notice.source)
  const excerpt = sourceExcerpt(notice)
  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => { if (element?.open) element.close() }
  }, [])
  async function attach(file?: File) {
    if (!file || !notice.noticeId) return
    if (!/\.pdf$/i.test(file.name) || file.size > 10 * 1024 * 1024 || !file.size) {
      setAttachMessage('Choose a nonempty PDF up to 10 MB.')
      return
    }
    setAttaching(true)
    setAttachMessage('')
    try {
      const body = new FormData()
      body.append('pdf', file)
      const response = await fetch('/api/reviewed-notices/' + notice.noticeId + '/source-pdf', { method: 'POST', body })
      const result = await response.json()
      if (!response.ok || !result.sourcePdfId) throw new Error(result.message || 'Could not attach PDF.')
      setPdfId(result.sourcePdfId)
      setAttachMessage('Original PDF matched and attached.')
      window.dispatchEvent(new Event('reviewed-notice-saved'))
    } catch (error) {
      setAttachMessage(error instanceof Error ? error.message : 'Could not attach PDF.')
    } finally { setAttaching(false) }
  }
  return (
    <dialog ref={dialog} id="dashboard-source" aria-labelledby="source-viewer-title" onCancel={onClose}
      className="source-viewer rounded-xl border border-slate-300 bg-white p-5 text-slate-900 shadow-xl">
      <div className="flex items-start justify-between gap-3">
        <div>
          <h2 id="source-viewer-title" className="text-xl font-semibold">{notice.title}</h2>
          <p className="text-sm">Source · {notice.source}{page && ` · Page ${page}`}</p>
        </div>
        <button type="button" className={buttonStyles('icon')} aria-label="Close source viewer" onClick={onClose}><X size={18} /></button>
      </div>
      <h3 className="mt-4 font-semibold">{notice.evidence ? 'Relevant source row' : page ? 'Source page excerpt' : 'Source excerpt'}</h3>
      {notice.ocr && <p className="mt-1 text-sm">This page was read using OCR. Verify the text against the original PDF.</p>}
      {excerpt ? <pre className="mt-2 max-h-56 overflow-auto whitespace-pre-wrap break-words rounded-lg bg-slate-100 p-3 text-sm">{excerpt}</pre>
        : <p className="text-sm">No source text is available for this event.</p>}
      <div className="mt-4 flex flex-wrap items-center gap-3">
        {pdf && <button type="button" className={buttonStyles('secondary')} onClick={() => setShowPdf(!showPdf)}>
          {showPdf ? 'Hide PDF preview' : 'Preview original PDF'}
        </button>}
        {pdf && <a href={pdf} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 text-sm underline">
          <ExternalLink size={15} /> Open PDF in new tab
        </a>}
        {external && <a href={external} target="_blank" rel="noreferrer" className="text-sm underline">Open source website</a>}
      </div>
      {!pdf && <p className="mt-3 text-sm">Original PDF unavailable.{notice.noticeId && ' Attach the matching original to enable preview.'}</p>}
      {!pdf && notice.noticeId && <label className="mt-3 block text-sm">Attach original PDF
        <input type="file" accept=".pdf,application/pdf" disabled={attaching} className="mt-1 block"
          onChange={event => { const file = event.target.files?.[0]; event.target.value = ''; void attach(file) }} />
      </label>}
      {attaching && <p role="status">Checking PDF…</p>}
      {attachMessage && <p role="status" className="mt-2 text-sm">{attachMessage}</p>}
      {showPdf && pdf && <iframe title={`Original PDF${page ? ' · page ' + page : ''}`} src={pdf}
        className="mt-4 h-[55vh] w-full rounded border border-slate-300" />}
    </dialog>
  )
}
