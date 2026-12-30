import { useEffect, useState } from 'react'
import { NoticeUpload } from '../components/NoticeUpload'
import { AlertsCalendar } from '../components/AlertsCalendar'
import { PageHeader } from '../components/PageHeader'
import { StudentDashboard } from '../components/StudentDashboard'
import { StudentProfilePanel } from '../components/StudentProfilePanel'
import { ReviewedNotices, type ReviewedNotice } from '../components/ReviewedNotices'
import { WorkspaceInsights } from '../components/WorkspaceInsights'
import type { DashboardNotice } from '../types/dashboard'
import { localDateString } from '../utils/dashboardDates'
import { compareNoticeEvents } from '../utils/revisionDates'
import { conflictCards, profileQuery, type ConflictResponse } from '../utils/workspaceApi'
import { eventOverlaps, type EventOverlap } from '../utils/workspaceInsights'
import type { DateRevision } from '../utils/academicCalendar'
import { filterDashboardForProfile, profileStorageKey, readStudentProfile, type StudentProfile } from '../utils/studentProfile'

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
  const [revisions, setRevisions] = useState<DateRevision[]>([])
  const [revisionError, setRevisionError] = useState(false)
  const [serverConflicts, setServerConflicts] = useState<ConflictResponse[] | null>(null)
  const [conflictError, setConflictError] = useState(false)
  const [profile, setProfile] = useState<StudentProfile | null>(readStudentProfile)
  useEffect(() => {
    const syncProfile = (event: StorageEvent) => {
      if (event.key === profileStorageKey || event.key === null) setProfile(readStudentProfile())
    }
    window.addEventListener('storage', syncProfile)
    return () => window.removeEventListener('storage', syncProfile)
  }, [])
  function saveProfile(next: StudentProfile | null) {
    setProfile(next)
    try {
      if (next) window.localStorage.setItem(profileStorageKey, JSON.stringify(next))
      else window.localStorage.removeItem(profileStorageKey)
      return true
    } catch { return false }
  }
  useEffect(() => {
    let active = true
    async function load() {
      try {
        const response = await fetch('/api/reviewed-notices')
        if (response.ok) {
          const notices: ReviewedNotice[] = await response.json()
          if (active) setSaved(notices)
        }
      } catch {
        // The saved-notices list displays connection errors.
      }
      try {
        const response = await fetch('/api/reviewed-notices/revision-summary')
        if (!response.ok) throw new Error()
        const items: DateRevision[] = await response.json()
        if (active) { setRevisions(items); setRevisionError(false) }
      } catch {
        if (active) setRevisionError(true)
      }
    }
    load()
    window.addEventListener('reviewed-notice-saved', load)
    return () => { active = false; window.removeEventListener('reviewed-notice-saved', load) }
  }, [])
  useEffect(() => {
    let active = true
    setServerConflicts(null)
    setConflictError(false)
    if (!profile) return () => { active = false }
    fetch('/api/workspace/conflicts?' + profileQuery(profile)).then(response => {
      if (!response.ok) throw new Error()
      return response.json() as Promise<ConflictResponse[]>
    }).then(data => { if (active) setServerConflicts(data) })
      .catch(() => { if (active) setConflictError(true) })
    return () => { active = false }
  }, [profile, saved])
  const titles = Object.fromEntries(saved.map(notice => [notice.id, notice.title]))
  const updatedKeys = new Set(revisions.flatMap(revision =>
    compareNoticeEvents(revision.previousEvents, revision.currentEvents)
      .filter(change => change.status === 'modified' || change.status === 'added')
      .map(change => revision.noticeId + ':' + change.key)))
  const cards: DashboardNotice[] = []
  for (const notice of saved) {
    notice.events.forEach((event, index) => {
      if (event.reviewIssue || !event.date || !['date', 'deadline', 'exam'].includes(event.kind)) return
      cards.push({
        id: `${notice.id}:${event.eventKey ?? 'legacy-' + index}`, eventKey: event.eventKey,
        title: event.subject || notice.title,
        date: event.date, startDate: event.startDate, kind: event.kind as DashboardNotice['kind'], source: notice.source, text: notice.text,
        sourcePage: event.sourcePage, evidence: event.evidence, sourcePdfId: event.sourcePdfId || notice.sourcePdfId, noticeId: notice.id,
        ocr: Boolean(notice.ocrPages?.includes(Number(event.sourcePage))),
        paperCode: event.paperCode, examType: event.examType, category: event.category, eventClass: event.eventClass, branch: event.branch, semester: event.semester,
        eligibility: event.eligibility,
        subject: event.kind === 'exam' || event.paperCode || event.action?.includes('|') ? event.subject : undefined,
        startTime: event.startTime, endTime: event.endTime, reportingTime: event.reportingTime, venue: event.venue,
        updated: updatedKeys.has(notice.id + ':' + event.eventKey),
      })
    })
  }
  const allNotices = [...samples, ...cards]
  const personalized = filterDashboardForProfile(allNotices, profile)
  const conflicts: EventOverlap[] = profile && serverConflicts
    ? conflictCards(serverConflicts, personalized) : eventOverlaps(personalized)
  return (
    <div className="app-shell min-h-screen">
      <PageHeader />
      <main className="mx-auto max-w-6xl px-5 py-8 sm:px-8">
        <StudentProfilePanel profile={profile} notices={cards} onSave={saveProfile} />
        <StudentDashboard notices={personalized} />
        <AlertsCalendar notices={personalized} profile={profile}
          revisions={revisions} titles={titles} revisionError={revisionError} conflicts={conflicts} />
        <WorkspaceInsights notices={personalized} saved={saved} revisions={revisions} profile={profile} conflicts={conflicts} conflictError={conflictError} />
        <NoticeUpload />
        <ReviewedNotices />
      </main>
    </div>
  )
}
