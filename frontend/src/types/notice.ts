export type NoticeEvent = {
  date: string
  startDate?: string
  kind: string
  eventKey?: string
  subject?: string
  paperCode?: string
  branch?: string
  semester?: string
  category?: string
  eventClass?: string
  action?: string
  examType?: string
  startTime?: string
  endTime?: string
  reportingTime?: string
  venue?: string
  sourcePage?: string
  evidence?: string
  reviewIssue?: string
  identityConfirmed?: string
  eligibility?: string
  registrationStatus?: string
  sourcePdfId?: string
}

export type ReviewedNotice = {
  id: string
  title: string
  source: string
  text: string
  details: { label: string; value: string }[]
  events: NoticeEvent[]
  unresolvedDates: string[]
  series?: string
  sourcePdfId?: string | null
  ocrPages?: number[] | null
}
