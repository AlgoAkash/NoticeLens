import type { DashboardNotice } from '../types/dashboard'
import type { EventOverlap } from './workspaceInsights'
import type { StudentProfile } from './studentProfile'

export type SearchEvent = {
  noticeId: string; canonicalEventKey: string; title: string; subject: string
  paperCode?: string; kind: DashboardNotice['kind']; examType?: string
  date: string; startDate?: string; startTime?: string; endTime?: string
  reportingTime?: string; venue?: string; sourcePage?: number
  sourcePdfId?: string; sourceReference?: string
  audiences: { branch: string; semester: number; category: string }[]
}
type ConflictEvent = {
  noticeId: string; eventKey: string; subject: string; kind: string
  start: string; end: string; sourcePdfId?: string; sourcePage?: string
}
export type ConflictResponse = {
  first: ConflictEvent; second: ConflictEvent; overlapStart: string; overlapEnd: string
  overlapMinutes: number; type: EventOverlap['type']
}
export type DocumentVersion = { versionNumber: number; filename: string; sha256: string }
export type DocumentSeries = { id: string; title: string; versions: DocumentVersion[] }

export function profileQuery(profile: StudentProfile | null) {
  const params = new URLSearchParams()
  if (profile) { params.set('branch', profile.branch); params.set('semester', profile.semester) }
  return params
}

export function searchCards(events: SearchEvent[], cards: DashboardNotice[]): DashboardNotice[] {
  const byId = new Map(cards.map(card => [card.id, card]))
  return events.map(event => {
    const id = event.noticeId + ':' + event.canonicalEventKey
    const existing = byId.get(id)
    if (existing) return existing
    return {
      id, noticeId: event.noticeId, eventKey: event.canonicalEventKey,
      title: event.subject || event.title, subject: event.subject, kind: event.kind,
      date: event.date, startDate: event.startDate, startTime: event.startTime,
      endTime: event.endTime, reportingTime: event.reportingTime, venue: event.venue,
      paperCode: event.paperCode, examType: event.examType, source: event.sourceReference || '',
      sourcePdfId: event.sourcePdfId, sourcePage: event.sourcePage?.toString(), text: '',
      branch: [...new Set(event.audiences.map(a => a.branch))].join(','),
      semester: [...new Set(event.audiences.map(a => String(a.semester)))].join(','),
      category: event.audiences[0]?.category,
    }
  })
}

export function conflictCards(conflicts: ConflictResponse[], cards: DashboardNotice[]): EventOverlap[] {
  const byId = new Map(cards.map(card => [card.id, card]))
  return conflicts.flatMap(conflict => {
    const first = byId.get(conflict.first.noticeId + ':' + conflict.first.eventKey)
    const second = byId.get(conflict.second.noticeId + ':' + conflict.second.eventKey)
    // The cards also apply the profile's subject and eligibility filters.
    if (!first || !second) return []
    return [{ first, second, minutes: conflict.overlapMinutes, type: conflict.type,
      overlapStart: conflict.overlapStart, overlapEnd: conflict.overlapEnd }]
  })
}
