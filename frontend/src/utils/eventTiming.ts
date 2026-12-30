import type { DashboardNotice } from '../types/dashboard'

export function localTimestamp(date?: string, time?: string): number | null {
  if (!date || !/^\d{4}-\d{2}-\d{2}$/.test(date) ||
      !time || !/^([01]\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?$/.test(time)) return null
  // UTC here is a wall-clock coordinate, so local DST does not change overlap lengths.
  const value = Date.parse(date + 'T' + time + 'Z')
  return Number.isFinite(value) ? value : null
}

export function eventInterval(event: DashboardNotice): [number, number] | null {
  const start = localTimestamp(event.startDate || event.date, event.startTime)
  const end = localTimestamp(event.date, event.endTime)
  return start !== null && end !== null && start < end ? [start, end] : null
}

export function distinctExamSittings(events: DashboardNotice[]): DashboardNotice[] {
  const seen = new Set<string>()
  const scope = (value?: string) => (value ?? '').toUpperCase().replace(/[^A-Z0-9,|]/g, '')
    .split(/[,|]/).sort().join(',')
  return events.filter(event => {
    if (event.kind !== 'exam' || !event.paperCode || !event.examType) return true
    const key = [scope(event.branch), scope(event.semester), scope(event.paperCode), scope(event.examType),
      event.startDate || event.date, event.date, event.startTime, event.endTime].join('|')
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
}
