import type { DashboardNotice } from '../types/dashboard'

export function sourcePageNumber(value?: string) {
  return value && /^[1-9]\d{0,4}$/.test(value) ? Number(value) : undefined
}

export function sourceExcerpt(notice: Pick<DashboardNotice, 'text' | 'sourcePage' | 'evidence'> & Partial<Pick<DashboardNotice, 'title' | 'paperCode'>>) {
  const limit = 4000
  if (notice.evidence?.trim()) return notice.evidence.trim().slice(0, limit)
  const page = sourcePageNumber(notice.sourcePage)
  const pages = notice.text.split('\f')
  // Never display the full document when a page cannot be located.
  if (page && page > pages.length) return ''
  const text = page ? pages[page - 1] : pages[0] ?? ''
  if (page) {
    const lines = text.split('\n')
    const index = [notice.paperCode, notice.title].filter((s): s is string => Boolean(s?.trim()))
      .map(s => lines.findIndex(line => line.toLowerCase().includes(s.toLowerCase()))).find(i => i >= 0)
    if (index !== undefined) return lines.slice(Math.max(0, index - 1), index + 2).join('\n').trim().slice(0, limit)
  }
  return text.trim().slice(0, limit)
}

export function sourcePdfUrl(id?: string | null, page?: string) {
  if (!id || !/^[a-f0-9]{64}$/.test(id)) return undefined
  return '/api/notices/source-pdf/' + id + '#page=' + (sourcePageNumber(page) ?? 1)
}
