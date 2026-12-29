export function localDateString(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return [year, month, day].join('-')
}

export function daysUntil(date: string, today = new Date()): number {
  const [year, month, day] = date.split('-').map(Number)
  const target = Date.UTC(year, month - 1, day)
  const start = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())
  return Math.round((target - start) / 86400000)
}

export function urgencyFor(days: number) {
  if (days < 0) return { label: 'Past', style: 'bg-slate-100 text-slate-700' }
  if (days === 0) return { label: 'Today', style: 'bg-red-100 text-red-800' }
  if (days <= 3) return { label: 'Urgent', style: 'bg-red-100 text-red-800' }
  if (days <= 7) return { label: 'Soon', style: 'bg-amber-100 text-amber-900' }
  return { label: 'Upcoming', style: 'bg-emerald-100 text-emerald-800' }
}

export function formatNoticeDate(date: string): string {
  const [year, month, day] = date.split('-').map(Number)
  return new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' }).format(new Date(year, month - 1, day))
}

export function sourceUrl(source: string): string | undefined {
  try {
    const url = new URL(source)
    return ['https:', 'http:'].includes(url.protocol) ? url.href : undefined
  } catch {
    return undefined
  }
}
