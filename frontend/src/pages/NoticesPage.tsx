import { NoticeEmptyState } from '../components/NoticeEmptyState'
import { PageHeader } from '../components/PageHeader'

export function NoticesPage() {
  return (
    <div className="min-h-screen bg-slate-50">
      <PageHeader />
      <main className="mx-auto max-w-5xl px-6 py-8">
        <h2 className="mb-4 text-lg font-semibold text-slate-900">Campus notices</h2>
        <NoticeEmptyState />
      </main>
    </div>
  )
}
