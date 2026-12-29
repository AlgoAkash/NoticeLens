import { NoticeUpload } from '../components/NoticeUpload'
import { PageHeader } from '../components/PageHeader'

export function NoticesPage() {
  return (
    <div className="min-h-screen bg-slate-50">
      <PageHeader />
      <main className="mx-auto max-w-5xl px-6 py-8">
        <h2 className="mb-4 text-lg font-semibold text-slate-900">Campus notices</h2>
        <article aria-labelledby="sample-notice-title" className="rounded-lg border border-slate-200 bg-white p-5">
          <p className="text-sm font-medium text-slate-600">Sample notice</p>
          <h3 id="sample-notice-title" className="mt-1 text-lg font-semibold text-slate-900">
            Campus workshop registration
          </h3>
          <p className="mt-2 text-sm text-slate-600">Registration is open for the campus coding workshop.</p>
          <p className="mt-4 text-sm font-medium text-slate-900">
            Deadline: <time dateTime="2027-01-15">January 15, 2027</time>
            <span className="ml-2 rounded-full bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-900">Deadline updated</span>
          </p>
        </article>
        <NoticeUpload />
      </main>
    </div>
  )
}
