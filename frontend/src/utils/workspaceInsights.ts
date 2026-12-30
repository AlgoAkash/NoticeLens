import type { DashboardNotice } from '../types/dashboard'
import { localDateString } from './dashboardDates'
import { deadlineDuringExam } from './deadlineDuringExam'
import { distinctExamSittings, eventInterval } from './eventTiming'

export type EventClass = 'Exam' | 'Interview' | 'Workshop' | 'Scheduled' | 'Deadline' | 'Other'

export function eventClass(event: Pick<DashboardNotice, 'kind' | 'category' | 'title' | 'eventClass'>): EventClass {
  if (['Exam', 'Interview', 'Workshop', 'Scheduled', 'Deadline', 'Other'].includes(event.eventClass ?? '')) return event.eventClass as EventClass
  const category = (event.category ?? '').toLowerCase()
  const title = event.title.toLowerCase()
  if (event.kind === 'exam' || category === 'exam') return 'Exam'
  if (event.kind === 'deadline') return 'Deadline'
  if (/interview/.test(category) || /\binterview\b/.test(title)) return 'Interview'
  if (/workshop/.test(category) || /\bworkshop\b/.test(title)) return 'Workshop'
  if (event.kind === 'date' && (/session|scheduled|sports|finale|assessment|review/.test(category) || /\b(demo|session|orientation|webinar|talk|fair|exhibit|trials|assessment)\b/.test(title))) return 'Scheduled'
  if (event.kind === 'date') return 'Other'
  if (/deadline|submission|application/.test(category)) return 'Deadline'
  return 'Other'
}

const normalize = (value?: string) => (value ?? '').normalize('NFKC').toLowerCase().replace(/[^\p{L}\p{N}]+/gu, ' ').trim()
export function searchEvents(events: DashboardNotice[], query: string, category = 'All') {
  const words = normalize(query).split(' ').filter(Boolean)
  return events.filter(event => {
    const haystack = normalize([event.title, event.subject, event.paperCode, event.branch, event.semester,
      event.category, eventClass(event), event.source].join(' '))
    return (category === 'All' || eventClass(event) === category) && words.every(word => haystack.includes(word))
  })
}

export type EventOverlap = {
  first: DashboardNotice
  second: DashboardNotice
  minutes: number
  type: 'overlap' | 'deadline-during-exam'
  overlapStart?: string
  overlapEnd?: string
}

function sharedAudience(a: DashboardNotice, b: DashboardNotice, allowGeneral = false) {
  const scopes = (value?: string) => (value ?? '').split(/[,|]/).map(normalize).filter(Boolean)
  const branchesA = scopes(a.branch), branchesB = scopes(b.branch)
  const semestersA = scopes(a.semester), semestersB = scopes(b.semester)
  if (!allowGeneral && (!branchesA.length || !branchesB.length || !semestersA.length || !semestersB.length)) return false
  const intersects = (x: string[], y: string[]) => !x.length || !y.length || x.includes('all') || y.includes('all') || x.some(v => y.includes(v))
  return intersects(branchesA, branchesB) && intersects(semestersA, semestersB)
}

export function eventOverlaps(events: DashboardNotice[]): EventOverlap[] {
  const timed = distinctExamSittings(events).filter(e =>
    ['Exam', 'Interview', 'Workshop', 'Scheduled'].includes(eventClass(e)) && eventInterval(e))
  const overlaps: EventOverlap[] = []
  const seen = new Set<string>()
  for (let i = 0; i < timed.length; i++) for (let j = i + 1; j < timed.length; j++) {
    const a = timed[i], b = timed[j]
    if (a.id === b.id || !sharedAudience(a, b)) continue
    const key = [a.id, b.id].sort().join('|')
    if (seen.has(key)) continue
    const [aStart, aEnd] = eventInterval(a)!, [bStart, bEnd] = eventInterval(b)!
    const duration = (Math.min(aEnd, bEnd) - Math.max(aStart, bStart)) / 60000
    if (duration > 0) { overlaps.push({ first: a, second: b, minutes: duration, type: 'overlap' }); seen.add(key) }
  }
  // A cutoff is an instant. The exam includes its start and excludes its end.
  const exams = timed.filter(e => eventClass(e) === 'Exam')
  const deadlines = events.filter(e => eventClass(e) === 'Deadline')
  overlaps.push(...deadlineDuringExam(exams, deadlines))
  return overlaps
}

export function weeklyEvents(events: DashboardNotice[], today = new Date()) {
  const from = localDateString(today)
  const end = new Date(today)
  end.setDate(end.getDate() + 7)
  const to = localDateString(end)
  return {
    upcoming: events.filter(e => e.date >= from && e.date < to).sort((a, b) => a.date.localeCompare(b.date)),
    revised: events.filter(e => e.updated && !e.sample),
  }
}
