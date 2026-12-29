export type DashboardNotice = {
  id: string
  title: string
  date: string
  kind: 'deadline' | 'exam'
  source: string
  text: string
  sample?: boolean
  updated?: boolean
}
