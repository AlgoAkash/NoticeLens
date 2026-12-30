export type DashboardNotice = {
  id: string
  title: string
  date: string
  startDate?: string
  kind: 'date' | 'deadline' | 'exam'
  source: string
  text: string
  sourcePage?: string
  evidence?: string
  sourcePdfId?: string | null
  noticeId?: string
  ocr?: boolean
  eligibility?: string
  eventKey?: string
  paperCode?: string
  subject?: string
  examType?: string
  category?: string
  eventClass?: string
  branch?: string
  semester?: string
  startTime?: string
  endTime?: string
  reportingTime?: string
  venue?: string
  sample?: boolean
  updated?: boolean
}
