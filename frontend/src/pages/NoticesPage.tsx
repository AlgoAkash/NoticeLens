import { useEffect, useState } from 'react'
import { NoticeUpload } from '../components/NoticeUpload'
import { PageHeader } from '../components/PageHeader'
import { StudentDashboard } from '../components/StudentDashboard'
import { ReviewedNotices, type ReviewedNotice } from '../components/ReviewedNotices'
import type { DashboardNotice } from '../types/dashboard'
import { localDateString } from '../utils/dashboardDates'

function daysFromToday(offset: number) {
  const date = new Date()
  date.setDate(date.getDate() + offset)
  return localDateString(date)
}

function sampleNotices(): DashboardNotice[] {
  return [
    {
      id: 'sample-workshop', title: 'Campus workshop registration', kind: 'deadline',
      date: daysFromToday(2), source: 'Sample campus notice', sample: true, updated: true,
      text: 'Registration is open for the campus coding workshop.',
    },
    {
      id: 'sample-exam', title: 'Database Systems semester exam', kind: 'exam',
      date: daysFromToday(6), source: 'Sample examination notice', sample: true,
      text: 'The Database Systems semester exam is scheduled for the date shown on this card.',
    },
    {
      id: 'sample-project', title: 'Project proposal submission', kind: 'deadline',
      date: daysFromToday(12), source: 'Sample department notice', sample: true,
      text: 'Submit the project proposal to the department by the date shown on this card.',
    },
  ]
}

export function NoticesPage() {
  const [samples] = useState(sampleNotices)
  const [saved, setSaved] = useState<ReviewedNotice[]>([])
  useEffect(() => {
    async function load() {
      try {
        const response = await fetch('/api/reviewed-notices')
        if (response.ok) setSaved(await response.json())
      } catch {
        // The saved-notices list displays connection errors.
      }
    }
    load()
    window.addEventListener('reviewed-notice-saved', load)
    return () => window.removeEventListener('reviewed-notice-saved', load)
  }, [])
  const cards: DashboardNotice[] = []
  for (const notice of saved) {
    notice.events.forEach((event, index) => {
      if (event.kind !== 'deadline' && event.kind !== 'exam') return
      cards.push({
        id: `${notice.id}-${index}`, title: notice.title, date: event.date,
        kind: event.kind, source: notice.source, text: notice.text,
      })
    })
  }
  return (
    <div className="min-h-screen bg-[#f5f6fb]">
      <PageHeader />
      <main className="mx-auto max-w-6xl px-5 py-8 sm:px-8">
        <StudentDashboard notices={[...samples, ...cards]} />
        <NoticeUpload />
        <ReviewedNotices />
      </main>
    </div>
  )
}
