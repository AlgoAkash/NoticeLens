import type { DashboardNotice } from '../types/dashboard'
import { daysUntil } from './dashboardDates'

export const completedDatesStorageKey = 'noticelens.completedDates.v1'

// A rescheduled event needs attention again.
export function completionKey(notice: Pick<DashboardNotice, 'id' | 'date'>) {
  return JSON.stringify([notice.id, notice.date])
}

export function groupDashboardDates(notices: DashboardNotice[], completedKeys: string[]) {
  const keys = new Set(completedKeys)
  const sorted = [...notices].sort((a, b) => a.date.localeCompare(b.date))
  const isCompleted = (notice: DashboardNotice) => keys.has(completionKey(notice))
  return {
    upcoming: sorted.filter(n => daysUntil(n.date) >= 0),
    past: sorted.filter(n => daysUntil(n.date) < 0),
    isCompleted,
  }
}

export function readCompletedDates(): string[] {
  try {
    const value: unknown = JSON.parse(window.localStorage.getItem(completedDatesStorageKey) || '[]')
    return Array.isArray(value) ? value.filter((item): item is string => typeof item === 'string') : []
  } catch { return [] }
}

export function writeCompletedDates(keys: string[]) {
  try {
    window.localStorage.setItem(completedDatesStorageKey, JSON.stringify(keys))
    return true
  } catch { return false }
}
