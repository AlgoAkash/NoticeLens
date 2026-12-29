import { FileText } from 'lucide-react'

export function NoticeEmptyState() {
  return (
    <div className="rounded-lg border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
      <FileText aria-hidden="true" className="mx-auto mb-3 size-6 text-slate-500" />
      <p className="font-medium text-slate-900">No notices yet</p>
      <p className="mt-1 text-sm text-slate-600">Campus notices will appear here once they’re available.</p>
    </div>
  )
}
