import type { DashboardNotice } from '../types/dashboard'
import type { NoticeEvent } from '../types/notice'

export type StudentProfile = { branch: string; semester: string; subjects: string[] }
export const profileStorageKey = 'noticelens.student-profile.v1'
const normalize = (value = '') => value.trim().replace(/\s+/g, ' ').toUpperCase()
export const normalizeBranch = (value = '') => normalize(value).replace(/^BT[\s-]+/, '').replace(/[\s-]+/g, '')
const normalizeSubject = (value = '') => normalize(value).replace(/[^A-Z0-9]/g, '')

type SubjectOption = { name: string; code: string }
export function profileSubjectOptions(notices: DashboardNotice[], branch: string, semester: string): SubjectOption[] {
  const options = new Map<string, SubjectOption>()
  for (const notice of notices) {
    if (notice.kind !== 'exam' || (!notice.subject && !notice.paperCode)) continue
    const branches = (notice.branch ?? '').split(/[,|]/).map(normalizeBranch)
    const semesters = (notice.semester ?? '').split(/[,|]/).map(s => normalize(s).replace(/^(?:SEMESTER|SEM)\s*/, ''))
    if (branch.trim() && !branches.includes(normalizeBranch(branch))) continue
    if (semester && !semesters.includes(semester)) continue
    const option = { name: notice.subject?.trim() || notice.title, code: notice.paperCode?.trim() || '' }
    const key = normalizeSubject(option.name) + '|' + normalizeSubject(option.code)
    if (option.name || option.code) options.set(key, option)
  }
  return [...options.values()].sort((a, b) => a.name.localeCompare(b.name))
}

function subjectAliases(option: SubjectOption) {
  const words = option.name.match(/[A-Za-z0-9]+/g) ?? []
  const initials = words.map(word => word[0]).join('')
  const expanded = words.map(word => word.toLowerCase() === 'database' ? 'DB' : word[0]).join('')
  return [option.name, option.code, initials, expanded].map(normalizeSubject).filter(Boolean)
}

export function searchProfileSubjects(options: SubjectOption[], query: string) {
  const term = normalizeSubject(query)
  return term ? options.filter(option => subjectAliases(option).some(alias => alias.includes(term))) : []
}

export function resolveProfileSubject(options: SubjectOption[], query: string) {
  const term = normalizeSubject(query)
  const matches = term ? options.filter(option => subjectAliases(option).includes(term)) : []
  return matches.length === 1 ? matches[0] : undefined
}

export function subjectOptionValue(option: SubjectOption) { return option.code || option.name }

export function validateProfile(value: unknown): StudentProfile | null {
  if (!value || typeof value !== 'object') return null
  const input = value as Partial<StudentProfile>
  if (typeof input.branch !== 'string' || !input.branch.trim() || input.branch.trim().length > 80 ||
      typeof input.semester !== 'string' || !/^[1-8]$/.test(input.semester) ||
      !Array.isArray(input.subjects) || input.subjects.length > 100 ||
      input.subjects.some(s => typeof s !== 'string' || !s.trim() || s.trim().length > 160)) return null
  const subjects = Array.from(new Map(input.subjects.map(s => [normalize(s), s.trim()])).values())
  return { branch: input.branch.trim(), semester: input.semester, subjects }
}

export function readStudentProfile(): StudentProfile | null {
  try {
    if (typeof window === 'undefined') return null
    return validateProfile(JSON.parse(window.localStorage.getItem(profileStorageKey) ?? 'null'))
  } catch { return null }
}

type AcademicAudience = { branch?: string; semester?: string; subject?: string; paperCode?: string; kind?: string; eligibility?: string }

export function matchesStudentProfile(event: AcademicAudience, profile: StudentProfile | null): boolean {
  if (!profile) return true
  const branch = normalizeBranch(event.branch), semester = normalize(event.semester).replace(/^(?:SEMESTER|SEM)\s*/, '')
  if (event.eligibility && /(?:existing hostel residents|residents only)/i.test(event.eligibility)) return false
  // General deadlines without an audience remain visible to everyone.
  if (event.kind === 'exam' && (!branch || !semester)) return false
  const branches = (event.branch ?? '').split(/[,|]/).map(normalizeBranch)
  if (branch && branch !== 'ALL' && !branches.includes(normalizeBranch(profile.branch))) return false
  if (semester && !semester.split(/[,|]/).map(s => s.trim()).includes(profile.semester)) return false
  if (!profile.subjects.length) return true
  const subject = normalizeSubject(event.subject), code = normalizeSubject(event.paperCode)
  if (!subject && !code) return event.kind !== 'exam'
  const aliases = subjectAliases({ name: event.subject ?? '', code: event.paperCode ?? '' })
  return profile.subjects.some(s => aliases.includes(normalizeSubject(s)))
}

export function filterDashboardForProfile(notices: DashboardNotice[], profile: StudentProfile | null) {
  return notices.filter(notice => !profile || (!notice.sample && matchesStudentProfile(notice, profile)))
}

export function revisionEventMatchesProfile(event: NoticeEvent, profile: StudentProfile | null) {
  const subject = event.kind === 'exam' || event.paperCode || event.action?.includes('|') ? event.subject : undefined
  return matchesStudentProfile({ ...event, subject }, profile)
}
