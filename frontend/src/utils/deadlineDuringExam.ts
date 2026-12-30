import type { DashboardNotice } from '../types/dashboard'

type DeadlineConflict = {
  first: DashboardNotice
  second: DashboardNotice
  minutes: 0
  type: 'deadline-during-exam'
}

function minutes(time?: string) {
  const match = /^([01]\d|2[0-3]):([0-5]\d)(?::\d\d)?$/.exec(time ?? '')
  return match ? Number(match[1]) * 60 + Number(match[2]) : null
}

function sharedAudience(exam: DashboardNotice, deadline: DashboardNotice) {
  const scopes = (value?: string) => (value ?? '').split(/[,|]/)
    .map(s => s.trim().toUpperCase().replace(/[\s-]+/g, '')).filter(Boolean)
  const intersects = (a: string[], b: string[]) =>
    !a.length || !b.length || a.includes('ALL') || b.includes('ALL') || a.some(s => b.includes(s))
  return intersects(scopes(exam.branch), scopes(deadline.branch))
    && intersects(scopes(exam.semester), scopes(deadline.semester))
}

// Callers supply confirmed exams and deadlines. The exam interval is [start, end).
export function deadlineDuringExam(exams: DashboardNotice[], deadlines: DashboardNotice[]): DeadlineConflict[] {
  const result: DeadlineConflict[] = []
  const seen = new Set<string>()
  for (const exam of exams) {
    const start = minutes(exam.startTime), end = minutes(exam.endTime)
    if (start === null || end === null || end <= start || (exam.startDate && exam.startDate !== exam.date)) continue
    for (const deadline of deadlines) {
      const cutoff = minutes(deadline.endTime || deadline.startTime)
      if (exam.id === deadline.id || exam.date !== deadline.date || cutoff === null ||
          cutoff < start || cutoff >= end || !sharedAudience(exam, deadline)) continue
      const key = exam.id + '|' + deadline.id
      if (seen.has(key)) continue
      seen.add(key)
      result.push({ first: exam, second: deadline, minutes: 0, type: 'deadline-during-exam' })
    }
  }
  return result
}
